package com.qinghe.server.mapper;

import com.qinghe.pojo.vo.WarningVO;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface WarningMapper {
    // 显示起报时用于判级的阈值。
    String SELECT = """
            SELECT w.task_id,w.severity,t.peak_q,t.peak_at,
                   JSON_OBJECT('warnQ',s.provenance->'$.event.warnQ',
                               'guaranteeQ',s.provenance->'$.event.guaranteeQ') thresholds,
                   w.created_at,w.handled_at,a.reason opinion
            FROM warning w
            JOIN forecast_task t ON t.id=w.task_id
            JOIN forecast_snapshot s ON s.task_id=w.task_id
            LEFT JOIN audit_log a ON a.task_id=w.task_id AND a.action_code='WARNING_HANDLE'
            """;

    String FILTER = """
            <where>
                <if test="severity != null">AND w.severity=#{severity}</if>
                <if test="handled != null">AND (w.handled_at IS NOT NULL)=#{handled}</if>
            </where>
            """;

    @Select("<script>" + SELECT + FILTER +
            " ORDER BY w.created_at DESC,w.task_id DESC LIMIT #{size} OFFSET #{offset}</script>")
    List<WarningVO> list(String severity, Boolean handled, long offset, int size);

    @Select("<script>SELECT COUNT(*) FROM warning w " + FILTER + "</script>")
    int count(String severity, Boolean handled);

    @Select(SELECT + " WHERE w.task_id=#{id}")
    WarningVO detail(long id);

    @Select("""
            SELECT task_id FROM audit_log WHERE actor_id=#{actor} AND action_code='WARNING_HANDLE'
              AND detail->>'$.key'=BINARY #{key}
            """)
    Long previous(long actor, String key);

    @Update("UPDATE warning SET handled_at=NOW(3) WHERE task_id=#{id} AND handled_at IS NULL")
    int handle(long id);

    @Insert("""
            INSERT INTO audit_log(actor_id,task_id,object_type,object_key,action_code,reason,detail,occurred_at)
            SELECT #{actor},task_id,'WARNING',task_id,'WARNING_HANDLE',#{opinion},
                   JSON_OBJECT('key',#{key},'from','PENDING','to','HANDLED'),handled_at
            FROM warning WHERE task_id=#{id}
            """)
    void recordHandling(long id, long actor, String key, String opinion);
}
