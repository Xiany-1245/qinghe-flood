package com.qinghe.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.vo.ForecastDetail.Point;
import com.qinghe.pojo.vo.SimulationResult;
import com.qinghe.server.exception.ApiError;
import com.qinghe.server.mapper.ForecastMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ForecastResultService {
    private final ForecastMapper forecasts;
    private final ObjectMapper json;
    private final MessageService messages;

    // 按时段合并模拟和实测流量，保存全场结果。
    @Transactional(rollbackFor = Exception.class)
    public void save(long id, ForecastMapper.Snapshot snapshot, List<SimulationResult.Point> simulated,
                     List<Double> reference) throws JsonProcessingException {
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < simulated.size(); i++) {
            var p = simulated.get(i);
            points.add(new Point(p.time(), p.simulatedQ(), reference.get(i)));
        }
        var peak = Collections.max(points, Comparator.comparingDouble(Point::simulatedQ));
        forecasts.savePoints(id, points);
        forecasts.finish(id, peak, json.writeValueAsString(metrics(points, peak)));

        // 用起报时的阈值判级并发送内部提醒。
        if (peak.simulatedQ() >= snapshot.warnQ() && forecasts.isBusiness(id)) {
            boolean high = peak.simulatedQ() >= snapshot.guaranteeQ();
            forecasts.warn(id, high ? "GUARANTEE" : "ALERT");
            messages.task(id, "WARNING", high ? "保证流量预警" : "警戒预警",
                    "预报任务 " + id + " 的模拟洪峰为 " + peak.simulatedQ() + " m³/s", "FORECASTER", "LEADER");
        }
    }

    // 计算确定性系数、均方根误差及洪峰、峰时偏差。
    private Map<String, Object> metrics(List<Point> points, Point peak) {
        if (points.stream().anyMatch(p -> p.observedQ() == null)) {
            return Map.of("unavailableReason", "实测流量缺失或无效，暂停全场评分");
        }
        var observedPeak = Collections.max(points, Comparator.comparingDouble(Point::observedQ));
        double mean = points.stream().mapToDouble(Point::observedQ).average().orElseThrow();
        double sse = 0, sst = 0;
        for (var p : points) {
            sse += Math.pow(p.simulatedQ() - p.observedQ(), 2);
            sst += Math.pow(p.observedQ() - mean, 2);
        }
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("rmse", Math.sqrt(sse / points.size()));
        values.put("peakErrorQ", peak.simulatedQ() - observedPeak.observedQ());
        values.put("peakErrorHours", Duration.between(observedPeak.time(), peak.time()).toMinutes() / 60.0);
        if (points.stream().allMatch(p -> p.observedQ().equals(observedPeak.observedQ()))) {
            values.put("unavailableReason", "实测流量恒定，无法计算 DC");
        } else {
            values.put("dc", 1 - sse / sst);
        }
        return values;
    }

    @Transactional
    public void fail(long id, String code, String message) {
        forecasts.fail(id);
        var error = ApiError.of(code, message);
        forecasts.audit(id, null, "FORECAST_FAILED", message, json.valueToTree(error).toString());
        if (!forecasts.isBusiness(id)) return;
        messages.task(id, "FAILED", "预报计算失败", "预报任务 " + id + "：" + message, "FORECASTER", "ADMIN");
    }
}
