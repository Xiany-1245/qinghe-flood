package com.qinghe.engine.calibration;

import com.qinghe.engine.pojo.CalibrationResult;
import com.qinghe.engine.pojo.EventSimulation;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.ModelParams.ParameterRange;
import lombok.RequiredArgsConstructor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

@RequiredArgsConstructor
public final class CoordinateSearchCalibrator implements Calibrator {

    private final int starts;
    private final int rounds;
    private final long seed;

    @Override
    public CalibrationResult calibrate(CalibrationBatch batch, Map<String, ParameterRange> ranges) {
        if (starts < 1 || rounds < 1) {
            throw new IllegalArgumentException("起点数和搜索轮数都应大于 0");
        }

        Map<String, Double> initial = new LinkedHashMap<>();
        ranges.forEach((name, range) -> initial.put(name, range.initial()));
        ModelParams params = ModelParams.from(initial);
        if (!canRoute(batch, params)) {
            throw new IllegalArgumentException("初始 KE、X 与时段长度不匹配，河道演算系数出现负值");
        }
        List<EventSimulation> before = batch.simulate(params);
        double bestDc = CalibrationResult.meanDc(before);
        Map<String, Double> best = initial;
        Random random = new Random(seed);

        for (int i = 0; i < starts; i++) {
            Map<String, Double> values = new LinkedHashMap<>(initial);
            if (i > 0) {
                ranges.forEach((name, range) -> values.put(name,
                        range.min() + random.nextDouble() * (range.max() - range.min())));
                if (!canRoute(batch, ModelParams.from(values))) {
                    values.put("KE", initial.get("KE"));
                    values.put("X", initial.get("X"));
                }
            }
            double dc = search(batch, ranges, values);
            if (dc > bestDc) {
                bestDc = dc;
                best = values;
            }
        }

        List<EventSimulation> after = batch.simulate(ModelParams.from(best));
        return new CalibrationResult(Map.copyOf(best), before, after);
    }

    private double search(CalibrationBatch batch, Map<String, ParameterRange> ranges,
                          Map<String, Double> values) {
        double dc = score(batch, values);
        double step = 0.25;
        for (int round = 0; round < rounds; round++) {
            double previous = dc;
            for (String name : ranges.keySet()) {
                ParameterRange range = ranges.get(name);
                double current = values.get(name);
                double delta = (range.max() - range.min()) * step;
                double chosen = current;

                // 固定其他参数，分别向两边试一步
                for (double next : new double[]{current - delta, current + delta}) {
                    double candidate = Math.max(range.min(), Math.min(range.max(), next));
                    if (candidate == current) {
                        continue;
                    }
                    values.put(name, candidate);
                    double trial = score(batch, values);
                    if (trial > dc) {
                        dc = trial;
                        chosen = candidate;
                    }
                }
                values.put(name, chosen);
            }
            if (dc == previous) {
                step /= 2;
            }
        }
        return dc;
    }

    private double score(CalibrationBatch batch, Map<String, Double> values) {
        ModelParams params = ModelParams.from(values);
        if (!canRoute(batch, params)) {
            return Double.NEGATIVE_INFINITY;
        }
        return CalibrationResult.meanDc(batch.simulate(params));
    }

    // 保证马斯京根公式中的 C0 和 C2 非负
    private boolean canRoute(CalibrationBatch batch, ModelParams params) {
        double halfStep = batch.getStepHours() / 2.0;
        return params.getKe() * params.getX() <= halfStep
                && halfStep <= params.getKe() * (1 - params.getX());
    }
}
