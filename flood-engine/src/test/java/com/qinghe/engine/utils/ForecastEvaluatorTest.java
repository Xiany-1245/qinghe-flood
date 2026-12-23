package com.qinghe.engine.utils;

import com.qinghe.engine.model.XajModel;
import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.EventSimulation.ForecastMetrics;
import com.qinghe.engine.pojo.FloodEvent;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.ModelResult;
import org.junit.jupiter.api.Test;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ForecastEvaluatorTest {

    private static final double EPS = 1e-8;
    private static final LocalDateTime START = LocalDateTime.of(2023, 6, 22, 0, 0);

    @Test
    void checksEvent1WithInitialParams() throws Exception {
        BasinInfo basin = BasinInfoCsvReader.read(sample("basin_info.csv"));
        ModelParams params = ModelParamsCsvReader.read(sample("params_initial.csv"));
        int step = basin.getStepHours();
        FloodEvent event = EventIndexCsvReader.read(sample("events_index.csv"), step).stream()
                .filter(e -> "event1".equals(e.getEventId())).findFirst().orElseThrow();
        List<Observation> rows = ObservationValidator.readStrict(sample("events/event1.csv"), step);
        List<ModelResult> results = new XajModel().simulate(rows, event.getInitialState(), params, basin);

        ForecastMetrics metrics = ForecastEvaluator.evaluate(rows, results);
        assertEquals(40, results.size());
        assertEquals(0.8186887435, metrics.getDc(), EPS);
        assertEquals(31.9730507692, metrics.getRmse(), EPS);
    }

    @Test
    void perfectFit() {
        ForecastMetrics metrics = ForecastEvaluator.evaluate(observed(0, 5, 20), simulated(0, 5, 20));
        assertEquals(1, metrics.getDc(), EPS);
        assertEquals(0, metrics.getRmse(), EPS);
    }

    @Test
    void matchesHandCalculation() {
        // 实测均值为 3，离差平方和为 8，误差平方和为 2
        ForecastMetrics metrics = ForecastEvaluator.evaluate(observed(1, 3, 5), simulated(2, 3, 4));
        assertEquals(0.75, metrics.getDc(), EPS);
        assertEquals(Math.sqrt(2.0 / 3), metrics.getRmse(), EPS);
    }

    @Test
    void predictingObservedMeanGivesZeroDc() {
        ForecastMetrics metrics = ForecastEvaluator.evaluate(observed(1, 3, 5), simulated(3, 3, 3));
        assertEquals(0, metrics.getDc(), EPS);
    }

    @Test
    void allowsNegativeDc() {
        ForecastMetrics metrics = ForecastEvaluator.evaluate(observed(1, 3), simulated(3, 1));
        assertEquals(-3, metrics.getDc(), EPS);
        assertEquals(2, metrics.getRmse(), EPS);
    }

    @Test
    void stillComputesRmseWhenDcIsUndefined() {
        ForecastMetrics metrics = ForecastEvaluator.evaluate(observed(2, 2, 2), simulated(1, 3, 1));
        assertNull(metrics.getDc());
        assertEquals(1, metrics.getRmse(), EPS);

        ForecastMetrics single = ForecastEvaluator.evaluate(observed(5), simulated(5));
        assertNull(single.getDc());
        assertEquals(0, single.getRmse(), EPS);
    }

    @Test
    void rejectsEmptyOrUnequalSeries() {
        assertThrows(IllegalArgumentException.class, () -> ForecastEvaluator.evaluate(List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> ForecastEvaluator.evaluate(observed(1, 2), simulated(1)));
    }

    @Test
    void rejectsMismatchedTimes() {
        List<Observation> rows = observed(1, 2);
        rows.get(1).setTime(START.plusHours(7));
        assertThrows(IllegalArgumentException.class, () -> ForecastEvaluator.evaluate(rows, simulated(1, 2)));
    }

    @Test
    void rejectsDuplicateOrReversedTimes() {
        List<Observation> rows = observed(1, 2);
        List<ModelResult> results = simulated(1, 2);
        rows.get(1).setTime(START);
        assertThrows(IllegalArgumentException.class, () ->
                ForecastEvaluator.evaluate(rows, List.of(results.get(0), results.get(0))));
        rows.get(0).setTime(START.plusHours(6));
        assertThrows(IllegalArgumentException.class, () ->
                ForecastEvaluator.evaluate(rows, List.of(results.get(1), results.get(0))));
    }

    @Test
    void rejectsMissingOrInvalidFlows() {
        List<Observation> rows = observed(1, 2);
        assertThrows(IllegalArgumentException.class, () -> ForecastEvaluator.evaluate(rows, simulated(1, Double.NaN)));
        assertThrows(IllegalArgumentException.class, () -> ForecastEvaluator.evaluate(rows, simulated(1, -1)));
        for (Double value : new Double[]{null, -999.0, Double.POSITIVE_INFINITY}) {
            rows.get(1).setObservedFlow(value);
            assertThrows(IllegalArgumentException.class, () -> ForecastEvaluator.evaluate(rows, simulated(1, 2)));
        }
    }

    private List<Observation> observed(double... flows) {
        List<Observation> rows = new ArrayList<>();
        for (int i = 0; i < flows.length; i++) {
            Observation row = new Observation();
            row.setTime(START.plusHours(6L * i));
            row.setObservedFlow(flows[i]);
            rows.add(row);
        }
        return rows;
    }

    private List<ModelResult> simulated(double... flows) {
        List<ModelResult> results = new ArrayList<>();
        for (int i = 0; i < flows.length; i++) {
            results.add(ModelResult.builder().time(START.plusHours(6L * i)).simulatedFlow(flows[i]).build());
        }
        return results;
    }

    private Path sample(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/" + name).toURI());
    }
}
