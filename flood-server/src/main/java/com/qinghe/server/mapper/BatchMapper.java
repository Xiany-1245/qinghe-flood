package com.qinghe.server.mapper;

import com.qinghe.pojo.entity.FloodEvent;
import com.qinghe.pojo.entity.Station;
import com.qinghe.server.utils.ObservationCsv;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface BatchMapper {
    // 同一预报员的重复上传串行检查，避免并发创建两个批次。
    @Select("SELECT id FROM sys_user WHERE id = #{actorId} FOR UPDATE")
    long lockActor(long actorId);

    @Select("""
            SELECT detail FROM audit_log
            WHERE actor_id = #{actorId} AND action_code = 'CSV_IMPORT'
              AND object_type = 'IMPORT_REQUEST' AND object_key = BINARY #{key}
            """)
    String findImport(long actorId, String key);

    @Insert("""
            INSERT INTO audit_log(actor_id, object_type, object_key, action_code, detail, occurred_at)
            VALUES(#{actorId}, 'IMPORT_REQUEST', #{key}, 'CSV_IMPORT', #{detail}, CURRENT_TIMESTAMP(3))
            """)
    void logImport(long actorId, String key, String detail);

    @Select("""
            SELECT e.start_at, e.end_at, e.period_count, b.step_hours
            FROM flood_event e JOIN basin b ON b.id = e.basin_id WHERE e.id = #{id}
            """)
    FloodEvent event(long id);

    @Select("""
            SELECT s.id, s.code, s.name, s.weight FROM station s
            JOIN flood_event e ON e.basin_id = s.basin_id
            WHERE e.id = #{eventId} AND s.kind = 'RAIN' ORDER BY s.id
            """)
    List<Station> stations(long eventId);

    @Insert("""
            INSERT INTO import_batch(event_id, file_name, file_digest, status, imported_at, checked_at)
            VALUES(#{eventId}, #{name}, #{digest}, #{status}, #{now}, #{now})
            """)
    void insertBatch(long eventId, String name, String digest, String status, LocalDateTime now);

    // 事务内使用同一连接，紧跟自增主键的插入语句调用。
    @Select("SELECT LAST_INSERT_ID()")
    long lastId();

    @Insert("""
            INSERT INTO observation(batch_id, line_no, observed_at, rain_mm, em_mm, observed_q, raw_row)
            VALUES(#{batchId}, #{row.line}, #{row.time}, #{row.rain}, #{row.em}, #{row.q}, #{raw})
            """)
    void insertRow(long batchId, ObservationCsv.Row row, String raw);

    @Insert("""
            <script>
            INSERT INTO station_rain(obs_id, station_id, rain_mm) VALUES
            <foreach collection="values" item="reading" separator=",">
                (#{obsId}, #{reading.stationId}, #{reading.rain})
            </foreach>
            </script>
            """)
    void insertRain(long obsId, List<ObservationCsv.Reading> values);

    @Insert("""
            INSERT INTO quality_issue(batch_id, line_no, observed_at, field_name, raw_value,
                                      kind, blocking, open_key, found_at)
            VALUES(#{batchId}, #{issue.line}, #{issue.time}, #{issue.field}, #{issue.raw},
                   #{issue.kind}, #{issue.blocking}, #{key}, #{now})
            """)
    void insertIssue(long batchId, ObservationCsv.Issue issue, String key, LocalDateTime now);

    @Insert("""
            INSERT INTO inbox(user_id, event_key, body, created_at)
            SELECT id, CONCAT('QUALITY:', #{issueId}),
                   JSON_OBJECT('type', 'QUALITY', 'title', '观测数据异常', 'batchId', #{batchId},
                               'body', CONCAT('批次 ', #{batchId}, ' 的 ', #{field}, ' 存在异常，请复核。')),
                   CURRENT_TIMESTAMP(3)
            FROM sys_user WHERE enabled=1 AND role_code IN ('FORECASTER','LEADER')
            """)
    void notifyIssue(long issueId, long batchId, String field);

    default void addIssue(long batchId, ObservationCsv.Issue issue, LocalDateTime now) {
        insertIssue(batchId, issue, issue.key(), now);
        notifyIssue(lastId(), batchId, issue.field());
    }
}
