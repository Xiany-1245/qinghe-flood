package com.qinghe.server.service;

import com.qinghe.pojo.vo.JobVO;
import com.qinghe.server.mapper.JobMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicReference;

@Component
@RequiredArgsConstructor
public class JobScheduler {
    private final TaskScheduler scheduler;
    private final JobMapper jobs;
    private final Map<Long, ScheduledFuture<?>> plans = new HashMap<>();

    // 服务启动时恢复已启用的计划。
    @EventListener(ApplicationReadyEvent.class)
    public synchronized void restore() {
        jobs.enabled().forEach(this::schedule);
    }

    // 配置提交后取消旧计划，按最新启停状态重新排程。
    @TransactionalEventListener
    public synchronized void refresh(JobVO changed) {
        schedule(jobs.find(changed.jobId()));
    }

    private void schedule(JobVO job) {
        var old = plans.remove(job.jobId());
        if (old != null) old.cancel(false);
        if (!job.enabled()) return;

        var cron = new CronTrigger(job.cronExpr(), ZoneId.of(job.zoneId()));
        var planned = new AtomicReference<Instant>();
        var future = scheduler.schedule(() -> trigger(job, planned.get()), context -> {
            Instant next = cron.nextExecution(context);
            planned.set(next);
            return next;
        });
        plans.put(job.jobId(), future);
    }

    // 触发键使用实际时间点，数据库按青河当地时间记录。
    void trigger(JobVO job, Instant planned) {
        jobs.enqueue(job, "CRON:" + planned, LocalDateTime.ofInstant(planned, ZoneId.of("Asia/Shanghai")));
    }
}
