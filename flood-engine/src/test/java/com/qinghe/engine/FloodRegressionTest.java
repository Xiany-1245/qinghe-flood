package com.qinghe.engine;

import com.qinghe.engine.model.XajModel;
import com.qinghe.engine.pojo.EventSimulation;
import com.qinghe.engine.pojo.FloodEvent;
import com.qinghe.engine.utils.BasinInfoCsvReader;
import com.qinghe.engine.utils.EventIndexCsvReader;
import com.qinghe.engine.utils.ForecastEvaluator;
import com.qinghe.engine.utils.ModelParamsCsvReader;
import com.qinghe.engine.utils.ObservationValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class FloodRegressionTest {

    private static final double MAX_DC_DROP = 0.01;

    @Test
    void baselineCoversAllFourEvents() throws Exception {
        var file = Path.of(getClass().getResource("/regression/baseline.csv").toURI());
        var ids = Files.readAllLines(file).stream().skip(1)
                .map(line -> line.split(",")[0]).toList();
        assertEquals(List.of("event1", "event2", "event3", "event4"), ids);
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvFileSource(resources = "/regression/baseline.csv", numLinesToSkip = 1)
    void compareWithPhaseOne(String id, String purpose, double baselineDc, double baselineRmse,
                             double peak, int period, String peakAt) throws Exception {
        Path data = Path.of(getClass().getResource("/basin_info.csv").toURI()).getParent();
        var basin = BasinInfoCsvReader.read(data.resolve("basin_info.csv"));
        int step = basin.getStepHours();
        var params = ModelParamsCsvReader.read(data.resolve("regression/params_calibrated.csv"));
        FloodEvent event = EventIndexCsvReader.read(data.resolve("events_index.csv"), step)
                .stream().filter(e -> id.equals(e.getEventId())).findFirst().orElseThrow();
        assertEquals(purpose, event.getPurpose());
        assertEquals(id.equals("event4"), event.isValidation());
        assertEquals(6, step);

        // 四场都用一期同一套参数，实测流量只在计算完成后参与评分。
        var rows = ObservationValidator.readEvent(data, event, step);
        assertEquals(40, rows.size());
        var inputs = rows.stream().map(row -> row.withObservedFlow(null)).toList();
        inputs.forEach(row -> assertNull(row.getObservedFlow()));
        var results = new XajModel().simulate(inputs, event.getInitialState(), params, basin);
        var metrics = ForecastEvaluator.evaluate(rows, results);
        assertNotNull(metrics.getDc());
        assertTrue(Double.isFinite(metrics.getDc()) && Double.isFinite(metrics.getRmse()));
        var simulation = new EventSimulation(id, results, metrics);

        // 精度门槛逐场判断。RMSE、洪峰和峰现时间用于定位变化。
        System.out.printf(Locale.ROOT,
                "%s DC %.9f / %.9f, RMSE %.4f / %.4f, peak %.2f / %.2f, period %d / %d, time %s / %s%n",
                id, metrics.getDc(), baselineDc, metrics.getRmse(), baselineRmse,
                simulation.getPeakFlow(), peak, simulation.getPeakPeriod(), period,
                results.get(simulation.getPeakPeriod() - 1).getTime(), peakAt);
        assertTrue(metrics.getDc() >= baselineDc - MAX_DC_DROP,
                () -> id + " 的 DC 下降超过 0.01，基准 " + baselineDc + "，当前 " + metrics.getDc());
    }
}
