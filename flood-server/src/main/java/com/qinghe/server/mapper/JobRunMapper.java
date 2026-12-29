package com.qinghe.server.mapper;

import com.qinghe.pojo.dto.RunQuery;
import com.qinghe.pojo.vo.JobRunVO;
import org.apache.ibatis.annotations.*;
import java.time.OffsetDateTime;
import java.util.List;

@Mapper
public interface JobRunMapper {
    record Plan(String kind, Long schemeId, Long eventId, OffsetDateTime plannedAt, String zoneId) {}

    JobRunVO detail(long id);
    List<JobRunVO> list(@Param("q") RunQuery query, @Param("offset") long offset);
    int count(@Param("q") RunQuery query);

    @Insert("""
            INSERT INTO job_run(job_id,trigger_key,planned_at,status,details)
            SELECT id,#{key},NOW(3),'WAITING',
                   JSON_OBJECT('code',code,'kind',kind,'cronExpr',cron_expr,'zoneId',zone_id,
                               'schemeId',scheme_id,'eventId',event_id,'actorId',#{actor})
            FROM job_def WHERE id=#{jobId}
            """)
    int submit(long actor, String key, long jobId);

    @Select("SELECT id FROM job_run WHERE status='WAITING' ORDER BY planned_at,id LIMIT 10")
    List<Long> waiting();

    @Update("UPDATE job_run SET status='RUNNING',started_at=NOW(3) WHERE id=#{id} AND status='WAITING'")
    int claim(long id);

    @Select("""
            SELECT details->>'$.kind',NULLIF(details->>'$.schemeId','null') scheme_id,
                   NULLIF(details->>'$.eventId','null') event_id,planned_at,details->>'$.zoneId'
            FROM job_run WHERE id=#{id}
            """)
    Plan plan(long id);

    @Update("""
            UPDATE job_run SET status=#{status},ended_at=NOW(3),
                   details=JSON_MERGE_PATCH(details,CAST(#{result} AS JSON))
            WHERE id=#{id} AND status='RUNNING'
            """)
    void finish(long id, String status, String result);

    @Select("""
            SELECT id FROM import_batch WHERE event_id=#{eventId}
            ORDER BY imported_at DESC,id DESC LIMIT 1
            """)
    Long latest(long eventId);

    @Select("""
            SELECT id FROM (
                SELECT id,status,ROW_NUMBER() OVER(PARTITION BY event_id ORDER BY imported_at DESC,id DESC) AS rn
                FROM import_batch
            ) b WHERE rn=1 AND status!='REJECTED' ORDER BY id
            """)
    List<Long> latestBatches();

    @Select("SELECT id FROM forecast_task WHERE kind='BUSINESS' AND status='REVIEW' ORDER BY id FOR SHARE")
    List<Long> pendingReviews();

    @Select("SELECT 1")
    int ping();
}
