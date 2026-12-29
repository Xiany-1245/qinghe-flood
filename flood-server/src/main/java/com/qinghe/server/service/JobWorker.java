package com.qinghe.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.dto.ForecastRequest;
import com.qinghe.server.client.ModelClient;
import com.qinghe.server.mapper.JobRunMapper;
import com.qinghe.server.mapper.ReportMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class JobWorker {
    private final JobRunMapper runs;
    private final ReportMapper reports;
    private final ForecastService forecasts;
    private final BatchQualityService quality;
    private final MessageService messages;
    private final ModelClient model;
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
                case "HEALTH", "REPORT" -> health();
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
                case "HEALTH" -> health.containsValue("DOWN")
                        ? Map.of("services", health, "error", "服务健康检查异常") : Map.of("services", health);
                case "REPORT" -> report(id, health);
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

    private Map<String, String> health() {
        String state;
        try {
            state = model.health().status();
        } catch (RestClientException ex) {
            state = "DOWN";
        }
        return Map.of("server", "UP", "model", state, "mysql", runs.ping() == 1 ? "UP" : "DOWN");
    }

    private Map<String, Object> report(long id, Map<String, String> health) {
        ZoneId local = ZoneId.of("Asia/Shanghai");
        var end = LocalDateTime.now(local).truncatedTo(ChronoUnit.MILLIS);
        var start = end.toLocalDate().atStartOfDay();
        var metrics = Map.of("services", health, "statistics", reports.statistics(start, end));
        reports.save(id, start, end, json.valueToTree(metrics).toString());
        return Map.of("reportDate", start.toLocalDate().toString());
    }
}
