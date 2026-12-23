package com.qinghe.engine.model;

import com.qinghe.engine.pojo.CalibrationResult;
import com.qinghe.engine.pojo.EventSimulation;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.utils.ModelParamsCsvReader;
import com.qinghe.engine.utils.ModelParamsCsvReader.ParameterRange;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class ParameterCalibrator {

    private final CalibrationBatch batch;
    private final Map<String, ParameterRange> ranges;

    public static ParameterCalibrator load(Path directory) throws IOException {
        return new ParameterCalibrator(CalibrationBatch.load(directory),
                ModelParamsCsvReader.readRanges(directory.resolve("params_initial.csv")));
    }

    public CalibrationResult calibrate(int starts, int rounds, long seed) throws IOException {
        if (starts < 1 || rounds < 1) {
            throw new IllegalArgumentException("起点数和搜索轮数都应大于 0");
        }

        Map<String, Double> initial = new LinkedHashMap<>();
        ranges.forEach((name, range) -> initial.put(name, range.initial()));
        ModelParams params = ModelParamsCsvReader.toParams(initial);
        if (!canRoute(params)) {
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
                if (!canRoute(ModelParamsCsvReader.toParams(values))) {
                    values.put("KE", initial.get("KE"));
                    values.put("X", initial.get("X"));
                }
            }
            double dc = search(values, rounds);
            if (dc > bestDc) {
                bestDc = dc;
                best = values;
            }
        }

        List<EventSimulation> after = batch.simulate(ModelParamsCsvReader.toParams(best));
        return new CalibrationResult(Map.copyOf(best), before, after);
    }

    private double search(Map<String, Double> values, int rounds) throws IOException {
        double dc = score(values);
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
                    double trial = score(values);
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

    private double score(Map<String, Double> values) throws IOException {
        ModelParams params = ModelParamsCsvReader.toParams(values);
        if (!canRoute(params)) {
            return Double.NEGATIVE_INFINITY;
        }
        return CalibrationResult.meanDc(batch.simulate(params));
    }

    // 保证马斯京根公式中的 C0 和 C2 非负
    private boolean canRoute(ModelParams params) {
        double halfStep = batch.getStepHours() / 2.0;
        return params.getKe() * params.getX() <= halfStep
                && halfStep <= params.getKe() * (1 - params.getX());
    }

    public void save(CalibrationResult result, Path file) throws IOException {
        try (CSVPrinter csv = new CSVPrinter(Files.newBufferedWriter(file, StandardOpenOption.CREATE_NEW),
                CSVFormat.DEFAULT)) {
            csv.printRecord("参数", "含义", "单位", "参考范围", "参数值");
            for (String name : ranges.keySet()) {
                ParameterRange range = ranges.get(name);
                csv.printRecord(name, range.meaning(), range.unit(), range.min() + "~" + range.max(),
                        result.getValues().get(name));
            }
        }
    }
}
