package com.qinghe.engine;

import com.qinghe.engine.model.FloodModel;
import com.qinghe.engine.model.XajModel;
import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.EventSimulation;
import com.qinghe.engine.pojo.FloodEvent;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.ModelResult;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.utils.BasinInfoCsvReader;
import com.qinghe.engine.utils.EventIndexCsvReader;
import com.qinghe.engine.utils.ForecastEvaluator;
import com.qinghe.engine.utils.ModelParamsCsvReader;
import com.qinghe.engine.utils.ObservationValidator;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@RequiredArgsConstructor
public class ValidationRunner {

    private final FloodModel model;

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            throw new IllegalArgumentException("请依次传入数据目录、率定参数文件、检验结果文件");
        }
        ValidationRunner runner = new ValidationRunner(new XajModel());
        EventSimulation result = runner.run(Path.of(args[0]), Path.of(args[1]), Path.of(args[2]));
        System.out.printf(Locale.ROOT, "%s  DC %.6f  RMSE %.4f m³/s  模拟洪峰 %.2f m³/s  第%d时段%n",
                result.getEventId(), result.getMetrics().getDc(), result.getMetrics().getRmse(),
                result.getPeakFlow(), result.getPeakPeriod());
    }

    public EventSimulation run(Path directory, Path parameterFile, Path output) throws IOException {
        ModelParams params = ModelParamsCsvReader.read(parameterFile);
        BasinInfo basin = BasinInfoCsvReader.read(directory.resolve("basin_info.csv"));
        int step = basin.getStepHours();
        List<FloodEvent> events = EventIndexCsvReader.read(directory.resolve("events_index.csv"), step)
                .stream().filter(FloodEvent::isValidation).toList();
        if (events.size() != 1) {
            throw new IOException("场次索引中应有一场检验洪水，实际有 " + events.size() + " 场");
        }

        FloodEvent event = events.get(0);
        List<Observation> rows = ObservationValidator.readEvent(directory, event, step);
        // 实测流量只用于检验，不传给模型
        List<Observation> inputs = rows.stream().map(row -> row.withObservedFlow(null)).toList();
        List<ModelResult> results = model.simulate(inputs, event.getInitialState(), params, basin);
        EventSimulation simulation = new EventSimulation(event.getEventId(), results,
                ForecastEvaluator.evaluate(rows, results));
        save(output, rows, results);
        return simulation;
    }

    private static void save(Path file, List<Observation> rows, List<ModelResult> results) throws IOException {
        DateTimeFormatter format = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm");
        try (CSVPrinter csv = new CSVPrinter(Files.newBufferedWriter(file, StandardOpenOption.CREATE_NEW),
                CSVFormat.DEFAULT)) {
            csv.printRecord("时间", "实测流量(m³/s)", "模拟流量(m³/s)", "模拟减实测(m³/s)");
            for (int i = 0; i < rows.size(); i++) {
                Observation row = rows.get(i);
                double observed = row.getObservedFlow();
                double simulated = results.get(i).getSimulatedFlow();
                csv.printRecord(row.getTime().format(format), observed, simulated, simulated - observed);
            }
        }
    }
}
