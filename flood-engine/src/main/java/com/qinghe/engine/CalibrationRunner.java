package com.qinghe.engine;

import com.qinghe.engine.calibration.CalibrationBatch;
import com.qinghe.engine.calibration.Calibrator;
import com.qinghe.engine.calibration.CoordinateSearchCalibrator;
import com.qinghe.engine.model.FloodModel;
import com.qinghe.engine.model.XajModel;
import com.qinghe.engine.pojo.CalibrationResult;
import com.qinghe.engine.pojo.EventSimulation;
import com.qinghe.engine.pojo.ModelParams.ParameterRange;
import com.qinghe.engine.utils.ModelParamsCsvReader;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.Map;

@RequiredArgsConstructor
public class CalibrationRunner {

    private final FloodModel model;
    private final Calibrator calibrator;

    public static void main(String[] args) throws IOException {
        if (args.length != 5) {
            throw new IllegalArgumentException("请依次传入数据目录、输出文件、起点数、每个起点的轮数、随机种子");
        }
        Calibrator calibrator = new CoordinateSearchCalibrator(Integer.parseInt(args[2]),
                Integer.parseInt(args[3]), Long.parseLong(args[4]));
        CalibrationRunner runner = new CalibrationRunner(new XajModel(), calibrator);
        CalibrationResult result = runner.run(Path.of(args[0]), Path.of(args[1]));
        printSummary(result);
    }

    public CalibrationResult run(Path directory, Path output) throws IOException {
        CalibrationBatch batch = CalibrationBatch.load(directory, model);
        Map<String, ParameterRange> ranges = ModelParamsCsvReader.readRanges(directory.resolve("params_initial.csv"));
        CalibrationResult result = calibrator.calibrate(batch, ranges);
        save(result, ranges, output);
        return result;
    }

    private static void printSummary(CalibrationResult result) {
        for (int i = 0; i < result.getBefore().size(); i++) {
            EventSimulation before = result.getBefore().get(i);
            EventSimulation after = result.getAfter().get(i);
            System.out.printf(Locale.ROOT, "%s  DC %.6f -> %.6f  RMSE %.4f -> %.4f  洪峰 %.2f m³/s  第%d时段%n",
                    after.getEventId(), before.getMetrics().getDc(), after.getMetrics().getDc(),
                    before.getMetrics().getRmse(), after.getMetrics().getRmse(),
                    after.getPeakFlow(), after.getPeakPeriod());
        }
        System.out.printf(Locale.ROOT, "平均 DC %.6f -> %.6f%n",
                CalibrationResult.meanDc(result.getBefore()), CalibrationResult.meanDc(result.getAfter()));
    }

    private static void save(CalibrationResult result, Map<String, ParameterRange> ranges,
                             Path file) throws IOException {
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
