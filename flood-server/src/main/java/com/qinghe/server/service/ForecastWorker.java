package com.qinghe.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.dto.SimulationRequest;
import com.qinghe.pojo.vo.SimulationResult;
import com.qinghe.server.mapper.ForecastMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class ForecastWorker {
    private final ForecastMapper forecasts;
    private final ModelService model;
    private final ForecastResultService results;
    private final ObjectMapper json;

    // 按提交顺序领取已入库的起报任务。
    @Scheduled(fixedDelay = 1000)
    public void runNext() {
        Long id = forecasts.next();
        if (id != null) run(id);
    }

    public void run(long id) {
        if (forecasts.claim(id) == 0) return;
        try {
            var snapshot = forecasts.snapshot(id);
            var input = json.readerFor(SimulationRequest.class)
                    .without(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                    .<SimulationRequest>readValue(snapshot.input());
            List<Double> reference = json.readValue(snapshot.evaluation(), new TypeReference<>() {});
            var result = calculate(id, input);
            if (result == null) {
                results.fail(id, "FORECAST_FAILED", "连续三次模型计算失败");
            } else {
                results.save(id, snapshot, result.points(), reference);
            }
        } catch (HttpClientErrorException.NotFound ex) {
            results.fail(id, "MODEL_ARTIFACT_MISSING", "模型服务未提供原模型版本，无法继续计算");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            results.fail(id, "FORECAST_FAILED", "计算中断");
        } catch (JsonProcessingException | RuntimeException ex) {
            log.error("预报任务 {} 处理失败", id, ex);
            results.fail(id, "FORECAST_FAILED", "快照读取或结果入库失败");
        }
    }

    // 同一份输入最多计算三次，记录各次耗时和失败原因。
    private SimulationResult calculate(long id, SimulationRequest input)
            throws InterruptedException, JsonProcessingException {
        for (int attempt = 1; attempt <= 3; attempt++) {
            long start = System.nanoTime();
            SimulationResult result = null;
            String reason = null;
            HttpClientErrorException.NotFound missing = null;
            try {
                result = model.simulate("forecast-" + id + "-" + attempt, input);
                if (result.status() == SimulationResult.Status.FAILED) {
                    reason = result.error() == null ? "模型计算失败" : result.error().message();
                }
            } catch (RestClientException | TimeoutException ex) {
                reason = ex.getMessage();
                if (ex instanceof HttpClientErrorException.NotFound error
                        && error.getResponseBodyAsString().contains("MODEL_VERSION_UNAVAILABLE")) {
                    missing = error;
                }
            }
            boolean success = result != null && result.status() == SimulationResult.Status.SUCCEEDED;
            var detail = Map.of("attempt", attempt, "elapsedMs", (System.nanoTime() - start) / 1_000_000,
                    "success", success);
            if (reason != null && reason.length() > 512) reason = reason.substring(0, 512);
            forecasts.audit(id, null, "MODEL_ATTEMPT", reason, json.writeValueAsString(detail));
            if (missing != null) throw missing;
            if (success) return result;
        }
        return null;
    }
}
