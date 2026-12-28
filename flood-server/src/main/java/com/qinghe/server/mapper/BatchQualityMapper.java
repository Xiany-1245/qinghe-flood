package com.qinghe.server.mapper;

import com.qinghe.server.utils.ObservationCsv;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface BatchQualityMapper {
    @Select("SELECT id FROM import_batch WHERE id = #{id} FOR UPDATE")
    Long lockBatch(long id);

    @Select("""
            SELECT detail FROM audit_log
            WHERE actor_id = #{actor} AND action_code = #{action} AND object_type = 'IMPORT_BATCH'
              AND detail ->> '$.key' = BINARY #{key}
            """)
    String receipt(long actor, String action, String key);

    @Insert("""
            INSERT INTO audit_log(actor_id, object_type, object_key, action_code, reason, detail, occurred_at)
            VALUES(#{actor}, 'IMPORT_BATCH', #{batchId}, #{action}, #{reason}, #{detail}, CURRENT_TIMESTAMP(3))
            """)
    void audit(long actor, long batchId, String action, String reason, String detail);

    @Update("""
            UPDATE observation SET observed_at=#{row.time}, rain_mm=#{row.rain},
                em_mm=#{row.em}, observed_q=#{row.q}
            WHERE batch_id=#{batchId} AND line_no=#{row.line}
            """)
    void updateRow(long batchId, ObservationCsv.Row row);

    @Update("""
            UPDATE station_rain r JOIN observation o ON o.id=r.obs_id
            SET r.rain_mm=#{rain}
            WHERE o.batch_id=#{batchId} AND o.line_no=#{line} AND r.station_id=#{station}
            """)
    void updateStation(long batchId, int line, long station, double rain);

    @Select("SELECT open_key FROM quality_issue WHERE batch_id=#{batchId} AND resolved_at IS NULL")
    List<String> openKeys(long batchId);

    @Update("""
            UPDATE quality_issue SET blocking=#{issue.blocking}, line_no=#{issue.line}
            WHERE batch_id=#{batchId} AND open_key=#{key}
            """)
    void refresh(long batchId, String key, ObservationCsv.Issue issue);

    @Update("""
            UPDATE quality_issue SET resolved_at=CURRENT_TIMESTAMP(3), open_key=NULL
            WHERE batch_id=#{batchId} AND open_key=#{key}
            """)
    void resolve(long batchId, String key);

    @Update("UPDATE import_batch SET status=#{status}, checked_at=CURRENT_TIMESTAMP(3) WHERE id=#{batchId}")
    void finish(long batchId, String status);
}
