package com.qinghe.engine;

import com.qinghe.engine.model.ParameterCalibrator;
import com.qinghe.engine.pojo.CalibrationResult;
import com.qinghe.engine.pojo.EventSimulation;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

public class CalibrationRunner {

    public static void main(String[] args) throws IOException {
        if (args.length != 5) {
            throw new IllegalArgumentException("请依次传入数据目录、输出文件、起点数、每个起点的轮数、随机种子");
        }
        ParameterCalibrator calibrator = ParameterCalibrator.load(Path.of(args[0]));
        CalibrationResult result = calibrator.calibrate(Integer.parseInt(args[2]),
                Integer.parseInt(args[3]), Long.parseLong(args[4]));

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
        calibrator.save(result, Path.of(args[1]));
    }
}
