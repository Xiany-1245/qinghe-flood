package com.qinghe.server.service;

import com.qinghe.pojo.dto.JobRequest;
import com.qinghe.pojo.vo.JobVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.server.mapper.JobMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class JobService {
    private final JobMapper jobs;
    private final VersionAudit audit;
    private final ApplicationEventPublisher events;

    public PageResult<JobVO> list(int page, int size) {
        return new PageResult<>(jobs.list((page - 1L) * size, size), page, size, jobs.count());
    }

    public JobVO save(long actor, String key, Long id, JobRequest input) {
        String action = id == null ? "JOB_CREATE" : "JOB_UPDATE";
        String target = id == null ? input.code() : id.toString();
        return audit.write(actor, key, action, target, null, input, JobVO.class, () -> {
            validate(input);
            long jobId;
            if (id == null) {
                jobs.insert(input);
                jobId = jobs.insertedId();
            } else {
                if (jobs.lock(id) == null) throw new ResponseStatusException(NOT_FOUND, "执行计划不存在");
                jobs.update(id, input);
                jobId = id;
            }
            var job = jobs.find(jobId);
            events.publishEvent(job);
            return job;
        });
    }

    // 校验执行时间和自动起报的方案绑定。
    private void validate(JobRequest input) {
        if (!ZoneId.getAvailableZoneIds().contains(input.zoneId()) ||
                CronExpression.parse(input.cronExpr()).next(ZonedDateTime.now(ZoneId.of(input.zoneId()))) == null) {
            throw new ResponseStatusException(UNPROCESSABLE_ENTITY, "时区无效或计划没有可执行时间");
        }
        if (input.kind() != JobRequest.Kind.FORECAST) return;
        String status = jobs.schemeStatus(input.schemeId(), input.eventId());
        if (status == null) throw new ResponseStatusException(NOT_FOUND, "预报方案或场次不存在");
        if (!"ACTIVE".equals(status)) throw new ResponseStatusException(CONFLICT, "自动起报须绑定已启用的方案");
    }
}
