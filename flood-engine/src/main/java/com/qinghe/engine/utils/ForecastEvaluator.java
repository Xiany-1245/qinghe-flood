package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.ForecastMetrics;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.XajResult;

import java.time.LocalDateTime;
import java.util.List;

public final class ForecastEvaluator {

    private ForecastEvaluator() {
    }

    public static ForecastMetrics evaluate(List<Observation> observations, List<XajResult> results) {
        if (observations == null || observations.isEmpty() || results == null || results.isEmpty()) {
            throw new IllegalArgumentException("实测和模拟流量序列不能为空");
        }
        if (observations.size() != results.size()) {
            throw new IllegalArgumentException("实测和模拟流量的时段数不一致");
        }

        double mean = 0;
        double squaredErrors = 0;
        LocalDateTime previous = null;
        for (int i = 0; i < observations.size(); i++) {
            Observation row = observations.get(i);
            XajResult result = results.get(i);
            if (row == null || result == null || row.getTime() == null || !row.getTime().equals(result.getTime())) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 个时段缺少记录或时间不一致");
            }
            if (previous != null && !row.getTime().isAfter(previous)) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 个时段时间重复或倒序");
            }
            previous = row.getTime();

            Double observed = row.getObservedFlow();
            double simulated = result.getSimulatedFlow();
            if (observed == null || !Double.isFinite(observed) || observed < 0) {
                throw new IllegalArgumentException(row.getTime() + " 实测流量无效");
            }
            if (!Double.isFinite(simulated) || simulated < 0) {
                throw new IllegalArgumentException(row.getTime() + " 模拟流量无效");
            }

            mean += (observed - mean) / (i + 1);
            double error = observed - simulated;
            squaredErrors += error * error;
        }

        double squaredDeviations = 0;
        for (Observation row : observations) {
            double deviation = row.getObservedFlow() - mean;
            squaredDeviations += deviation * deviation;
        }

        Double dc = squaredDeviations == 0 ? null : 1 - squaredErrors / squaredDeviations;
        double rmse = Math.sqrt(squaredErrors / observations.size());
        return new ForecastMetrics(dc, rmse);
    }
}
