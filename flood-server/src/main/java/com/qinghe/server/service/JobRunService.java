package com.qinghe.server.service;

import com.qinghe.pojo.dto.RunQuery;
import com.qinghe.pojo.vo.JobRunVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.server.mapper.JobMapper;
import com.qinghe.server.mapper.JobRunMapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
@RequiredArgsConstructor
public class JobRunService {
    private final JobMapper jobs;
    private final JobRunMapper runs;
    private final VersionAudit audit;

    // 手动触发保留当前配置，不改变计划的启停状态。
    public JobRunVO submit(long actor, String key, long jobId) {
        return audit.write(actor, key, "JOB_RUN", String.valueOf(jobId), null, jobId, JobRunVO.class, () -> {
            String trigger = "MANUAL:" + actor + ":" + DigestUtils.sha256Hex(key);
            if (runs.submit(actor, trigger, jobId) == 0) {
                throw new ResponseStatusException(NOT_FOUND, "执行计划不存在");
            }
            return runs.detail(jobs.insertedId());
        });
    }

    public JobRunVO detail(long id) {
        var run = runs.detail(id);
        if (run == null) throw new ResponseStatusException(NOT_FOUND, "执行记录不存在");
        return run;
    }

    public PageResult<JobRunVO> list(RunQuery q) {
        var items = runs.list(q, (q.getPage() - 1L) * q.getSize());
        return new PageResult<>(items, q.getPage(), q.getSize(), runs.count(q));
    }
}
