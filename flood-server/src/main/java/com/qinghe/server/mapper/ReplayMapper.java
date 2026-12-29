package com.qinghe.server.mapper;

import org.apache.ibatis.annotations.*;
import java.time.OffsetDateTime;
import java.util.List;

@Mapper
public interface ReplayMapper {
    record Source(String kind, Double peakQ, long schemeId, String purpose, String modelVersion,
                  String artifact, Long modelId, Long paramId) {}
    record Previous(long taskId, long sourceId, long schemeId) {}
    record Difference(OffsetDateTime time, Double originalQ, Double simulatedQ, Double deltaQ) {}

    @Select("SELECT id,source_id,scheme_id FROM forecast_task WHERE request_key=#{key}")
    Previous previous(String key);

    @Select("""
            SELECT t.kind,t.peak_q,t.scheme_id,e.purpose,s.model_input->>'$.modelVersion',
                   s.provenance->>'$.model.artifactRef',s.provenance->>'$.scheme.modelId',
                   s.provenance->>'$.scheme.paramId'
            FROM forecast_task t JOIN import_batch b ON b.id=t.batch_id
            JOIN flood_event e ON e.id=b.event_id
            LEFT JOIN forecast_snapshot s ON s.task_id=t.id WHERE t.id=#{id}
            """)
    Source source(long id);

    @Insert("""
            INSERT INTO forecast_task(request_key,batch_id,scheme_id,source_id,kind,status,forecast_at,created_at)
            SELECT #{key},batch_id,#{schemeId},id,#{kind},'QUEUED',forecast_at,NOW(3)
            FROM forecast_task WHERE id=#{sourceId}
            """)
    void create(long sourceId, long schemeId, String kind, String key);

    // 原样重算直接复制原快照。
    @Insert("""
            INSERT INTO forecast_snapshot(task_id,model_input,evaluation,provenance,frozen_at)
            SELECT #{id},model_input,evaluation,provenance,NOW(3)
            FROM forecast_snapshot WHERE task_id=#{sourceId}
            """)
    void copy(long id, long sourceId);

    // 对比试验只替换参数值及对应的方案版本。
    @Insert("""
            INSERT INTO forecast_snapshot(task_id,model_input,evaluation,provenance,frozen_at)
            SELECT #{id},JSON_SET(model_input,'$.parameters',CAST(#{parameters} AS JSON)),evaluation,
                   JSON_SET(provenance,'$.scheme',CAST(#{scheme} AS JSON),'$.parameterVersion',#{version}),NOW(3)
            FROM forecast_snapshot WHERE task_id=#{sourceId}
            """)
    void compare(long id, long sourceId, String scheme, String version, String parameters);

    // 合并两条时间轴，缺少一侧流量时保留该时刻。
    @Select("""
            WITH times AS (
                SELECT point_at FROM forecast_point WHERE task_id=#{sourceId}
                UNION
                SELECT point_at FROM forecast_point WHERE task_id=#{id}
            )
            SELECT t.point_at,a.simulated_q original_q,b.simulated_q,b.simulated_q-a.simulated_q delta_q
            FROM times t
            LEFT JOIN forecast_point a ON a.task_id=#{sourceId} AND a.point_at=t.point_at
            LEFT JOIN forecast_point b ON b.task_id=#{id} AND b.point_at=t.point_at
            ORDER BY t.point_at
            """)
    List<Difference> differences(long id, long sourceId);
}
