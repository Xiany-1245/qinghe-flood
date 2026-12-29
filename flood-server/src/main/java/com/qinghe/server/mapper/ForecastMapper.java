package com.qinghe.server.mapper;

import com.qinghe.pojo.dto.ForecastRequest;
import com.qinghe.pojo.vo.ForecastDetail;
import com.qinghe.pojo.vo.ForecastDetail.Point;
import org.apache.ibatis.annotations.*;

import java.time.OffsetDateTime;
import java.util.List;

@Mapper
public interface ForecastMapper {
    record Submission(long taskId, String requestJson) {}
    record Event(String code, String initialState, double areaKm2, int stepHours,
                 double warnQ, double guaranteeQ, String config) {}
    record Reading(OffsetDateTime time, double rain, double em, Double observedQ) {}
    record Snapshot(String input, String evaluation, double warnQ, double guaranteeQ) {}

    @Select("""
            SELECT t.id, s.provenance->>'$.requestJson' FROM forecast_task t
            JOIN forecast_snapshot s ON s.task_id=t.id WHERE t.request_key=#{key}
            """)
    Submission previous(String key);

    @Select("SELECT id FROM scheme WHERE id=#{id} FOR SHARE")
    Long lockScheme(long id);

    @Select("""
            SELECT COUNT(*) FROM forecast_task t JOIN import_batch b ON b.id=t.batch_id
            WHERE t.id=#{id} AND b.event_id=#{eventId} AND t.kind='BUSINESS'
              AND t.status IN ('FAILED','REJECTED','ISSUED')
            """)
    boolean canRestart(long id, long eventId);

    @Select("""
            SELECT e.code,e.initial_state,b.area_km2,b.step_hours,b.warn_q,b.guarantee_q,b.config
            FROM flood_event e JOIN basin b ON b.id=e.basin_id WHERE e.id=#{eventId}
            """)
    Event event(long eventId);

    @Select("""
            SELECT observed_at,rain_mm,em_mm,observed_q FROM observation
            WHERE batch_id=#{batchId} ORDER BY line_no
            """)
    List<Reading> readings(long batchId);

    @Select("""
            SELECT id FROM audit_log WHERE object_type='IMPORT_BATCH' AND object_key=#{batchId}
              AND action_code='BATCH_CORRECT' ORDER BY id
            """)
    List<Long> corrections(String batchId);

    @Insert("""
            INSERT INTO forecast_task(request_key,batch_id,scheme_id,source_id,kind,status,forecast_at,created_at)
            VALUES(#{key},#{r.batchId},#{r.schemeId},#{r.sourceId},'BUSINESS','QUEUED',#{r.forecastAt},NOW(3))
            """)
    void create(String key, ForecastRequest r);

    @Insert("""
            INSERT INTO forecast_snapshot(task_id,model_input,evaluation,provenance,frozen_at)
            VALUES(#{id},#{input},#{evaluation},#{provenance},NOW(3))
            """)
    void freeze(long id, String input, String evaluation, String provenance);

    @Insert("""
            INSERT INTO audit_log(actor_id,task_id,object_type,object_key,action_code,reason,detail,occurred_at)
            VALUES(#{actor},#{id},'FORECAST_TASK',#{id},#{action},#{reason},#{detail},NOW(3))
            """)
    void audit(long id, Long actor, String action, String reason, String detail);

    @Select("""
            SELECT id FROM forecast_task WHERE status='QUEUED' AND kind='BUSINESS' ORDER BY id LIMIT 1
            """)
    Long next();

    @Update("UPDATE forecast_task SET status='RUNNING',started_at=NOW(3) WHERE id=#{id} AND status='QUEUED'")
    int claim(long id);

    @Select("""
            SELECT model_input,evaluation,provenance->>'$.event.warnQ',provenance->>'$.event.guaranteeQ'
            FROM forecast_snapshot WHERE task_id=#{id}
            """)
    Snapshot snapshot(long id);

    @Insert("""
            <script>
            INSERT INTO forecast_point(task_id,point_at,simulated_q,reference_q) VALUES
            <foreach collection="points" item="p" separator=",">
              (#{id},#{p.time},#{p.simulatedQ},#{p.observedQ})
            </foreach>
            </script>
            """)
    void savePoints(long id, List<Point> points);

    @Update("""
            UPDATE forecast_task SET status='READY',finished_at=NOW(3),
              peak_q=#{peak.simulatedQ},peak_at=#{peak.time},metrics=#{metrics} WHERE id=#{id}
            """)
    void finish(long id, Point peak, String metrics);

    @Update("UPDATE forecast_task SET status='FAILED',finished_at=NOW(3) WHERE id=#{id}")
    void fail(long id);

    @Insert("INSERT INTO warning(task_id,severity,created_at) VALUES(#{id},#{severity},NOW(3))")
    void warn(long id, String severity);

    @Insert("""
            INSERT INTO inbox(user_id,event_key,body,created_at)
            SELECT id,CONCAT(#{type},':',#{id}),
                   JSON_OBJECT('type',#{type},'title',#{title},'body',#{body},'taskId',#{id}),NOW(3)
            FROM sys_user WHERE enabled=1 AND role_code IN ('FORECASTER',#{role})
            """)
    void notifyUsers(long id, String type, String role, String title, String body);

    @Select("""
            SELECT t.id task_id,t.kind,t.status,t.batch_id,t.scheme_id,b.event_id,t.source_id,t.run_id,
                   t.created_at,t.forecast_at,t.finished_at,t.peak_q,t.peak_at,t.metrics,
                   IF(t.peak_q IS NULL,NULL,COALESCE(w.severity,'NORMAL')) severity,
                   s.provenance->'$.qualityNotes' quality_notes,a.detail failure
            FROM forecast_task t JOIN import_batch b ON b.id=t.batch_id
            JOIN forecast_snapshot s ON s.task_id=t.id
            LEFT JOIN warning w ON w.task_id=t.id
            LEFT JOIN audit_log a ON a.task_id=t.id AND a.action_code='FORECAST_FAILED'
            WHERE t.id=#{id}
            """)
    ForecastDetail detail(long id);

    @Select("SELECT point_at,simulated_q,reference_q FROM forecast_point WHERE task_id=#{id} ORDER BY point_at")
    List<Point> points(long id);
}
