package com.qinghe.server.mapper;

import com.qinghe.pojo.dto.JobRequest;
import com.qinghe.pojo.vo.JobVO;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface JobMapper {
    String SELECT = "SELECT id,code,kind,cron_expr,zone_id,enabled,scheme_id,event_id FROM job_def ";

    @Select(SELECT + "ORDER BY id DESC LIMIT #{size} OFFSET #{offset}")
    List<JobVO> list(long offset, int size);

    @Select("SELECT COUNT(*) FROM job_def")
    int count();

    @Select(SELECT + "WHERE id=#{id}")
    JobVO find(long id);

    @Select(SELECT + "WHERE enabled=1")
    List<JobVO> enabled();

    @Select("SELECT id FROM job_def WHERE id=#{id} FOR UPDATE")
    Long lock(long id);

    @Select("""
            SELECT s.status FROM scheme s JOIN flood_event e ON e.id=#{eventId}
            WHERE s.id=#{schemeId} FOR SHARE
            """)
    String schemeStatus(long schemeId, long eventId);

    @Insert("""
            INSERT INTO job_def(code,kind,cron_expr,zone_id,enabled,scheme_id,event_id)
            VALUES(#{code},#{kind},#{cronExpr},#{zoneId},#{enabled},#{schemeId},#{eventId})
            """)
    void insert(JobRequest input);

    @Select("SELECT LAST_INSERT_ID()")
    long insertedId();

    @Update("""
            UPDATE job_def SET code=#{input.code},kind=#{input.kind},cron_expr=#{input.cronExpr},
                   zone_id=#{input.zoneId},enabled=#{input.enabled},scheme_id=#{input.schemeId},event_id=#{input.eventId}
            WHERE id=#{id}
            """)
    void update(long id, JobRequest input);

    // 按计划时刻去重，保存触发时的配置副本。
    @Insert("""
            INSERT INTO job_run(job_id,trigger_key,planned_at,status,details)
            SELECT j.id,#{key},#{plannedAt},'WAITING',
                   JSON_OBJECT('code',j.code,'kind',j.kind,'cronExpr',j.cron_expr,'zoneId',j.zone_id,
                               'schemeId',j.scheme_id,'eventId',j.event_id)
            FROM job_def j WHERE j.id=#{job.jobId} AND j.enabled=1
              AND j.cron_expr=#{job.cronExpr} AND j.zone_id=#{job.zoneId}
            ON DUPLICATE KEY UPDATE trigger_key=job_run.trigger_key
            """)
    int enqueue(JobVO job, String key, LocalDateTime plannedAt);
}
