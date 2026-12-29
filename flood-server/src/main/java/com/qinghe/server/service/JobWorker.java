package com.qinghe.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.dto.ForecastRequest;
import com.qinghe.server.mapper.JobRunMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.io.UncheckedIOException;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class JobWorker {
    private final JobRunMapper runs;
    private final MonitorService monitor;
    private final ForecastService forecasts;
    private final BatchQualityService quality;
    private final MessageService messages;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;

    @Scheduled(fixedDelay = 1000)
    public void poll() {
        runs.waiting().forEach(this::execute);
    }

    // 领取执行记录，业务写入和成功状态一并提交。
    public void execute(long id) {
        if (runs.claim(id) == 0) return;
        try {
            var plan = runs.plan(id);
            var health = switch (plan.kind()) {
                case "HEALTH", "REPORT" -> monitor.services();
                default -> Map.<String, String>of();
            };
            transaction.executeWithoutResult(tx -> {
                var result = dispatch(id, plan, health);
                runs.finish(id, result.containsKey("error") ? "FAILED" : "SUCCESS", json.valueToTree(result).toString());
            });
        } catch (RuntimeException ex) {
            log.error("调度执行 {} 失败", id, ex);
            String reason = ex instanceof ResponseStatusException e ? e.getReason() : "执行失败，请查看服务日志";
            runs.finish(id, "FAILED", json.createObjectNode().put("error", reason).toString());
        }
    }

    private Map<String, Object> dispatch(long id, JobRunMapper.Plan plan, Map<String, String> health) {
        try {
            return switch (plan.kind()) {
                case "QC" -> inspect();
                case "FORECAST" -> forecast(id, plan);
                case "REMIND" -> remind(id);
                case "HEALTH" -> !health.values().stream().allMatch("UP"::equals)
                        ? Map.of("services", health, "error", "服务健康检查异常") : Map.of("services", health);
                case "REPORT" -> Map.of("reportDate", monitor.generate(id, health).toString());
                default -> Map.of("error", "未知任务类型");
            };
        } catch (JsonProcessingException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private Map<String, Object> inspect() throws JsonProcessingException {
        var batches = runs.latestBatches();
        int issues = 0;
        for (long batch : batches) issues += quality.inspect(batch).issueCount();
        return Map.of("batchCount", batches.size(), "issueCount", issues);
    }

    private Map<String, Object> forecast(long id, JobRunMapper.Plan plan) throws JsonProcessingException {
        Long batch = runs.latest(plan.eventId());
        if (batch == null) return Map.of("error", "该场次尚未导入观测数据");
        var input = new ForecastRequest(batch, plan.schemeId(), plan.plannedAt(), null, null, null);
        var task = forecasts.scheduled(id, input);
        return task == null ? Map.of("error", "最新批次 " + batch + " 未通过起报检查")
                : Map.of("taskId", task.taskId(), "batchId", batch);
    }

    private Map<String, Object> remind(long id) {
        var tasks = runs.pendingReviews();
        tasks.forEach(task -> messages.remind(id, task));
        return Map.of("reminded", tasks.size());
    }
}
