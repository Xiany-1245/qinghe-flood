package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.EventSimulation.ForecastMetrics;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.ModelResult;

import java.time.LocalDateTime;
import java.util.List;

public final class ForecastEvaluator {

    private ForecastEvaluator() {
    }

    public static ForecastMetrics evaluate(List<Observation> observations, List<ModelResult> results) {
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
            ModelResult result = results.get(i);
            checkPeriod(row, result, previous, i + 1);
            previous = row.getTime();

            double observed = row.getObservedFlow();
            mean += (observed - mean) / (i + 1);
            double error = observed - result.getSimulatedFlow();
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

    private static void checkPeriod(Observation row, ModelResult result, LocalDateTime previous, int period) {
        if (row == null || result == null || row.getTime() == null || !row.getTime().equals(result.getTime())) {
            throw new IllegalArgumentException("第 " + period + " 个时段缺少记录或时间不一致");
        }
        if (previous != null && !row.getTime().isAfter(previous)) {
            throw new IllegalArgumentException("第 " + period + " 个时段时间重复或倒序");
        }
        checkFlow(row.getObservedFlow(), row.getTime(), "实测流量");
        checkFlow(result.getSimulatedFlow(), row.getTime(), "模拟流量");
    }

    private static void checkFlow(Double flow, LocalDateTime time, String name) {
        if (flow == null || !Double.isFinite(flow) || flow < 0) {
            throw new IllegalArgumentException(time + " " + name + "无效");
        }
    }
}
