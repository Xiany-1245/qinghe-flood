package com.qinghe.engine.model;

import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.FloodEvent;
import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.ModelResult;
import com.qinghe.engine.utils.BasinInfoCsvReader;
import com.qinghe.engine.utils.EventIndexCsvReader;
import com.qinghe.engine.utils.ModelParamsCsvReader;
import com.qinghe.engine.utils.ObservationValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class XajModelTest {

    private static final double EPS = 1e-8;
    private final FloodModel model = new XajModel();
    private BasinInfo basin;
    private ModelParams params;
    private FloodEvent event;
    private List<Observation> rows;

    @BeforeEach
    void setUp() throws Exception {
        basin = BasinInfoCsvReader.read(sample("basin_info.csv"));
        params = ModelParamsCsvReader.read(sample("params_initial.csv"));
        int step = basin.getStepHours();
        event = EventIndexCsvReader.read(sample("events_index.csv"), step).get(0);
        rows = ObservationValidator.readStrict(sample("events/event1.csv"), step);
    }

    @Test
    void matchesEvent1Hydrograph() {
        // event1 参数初值下的模拟流量，单位为 m³/s
        double[] expected = {
                7.475000000, 7.281875000, 6.358218750, 5.648043229, 5.148467595,
                4.777688939, 4.480638175, 4.226893337, 5.660956936, 16.394629853,
                42.755783835, 111.146571702, 240.224945211, 244.155062547, 170.147631928,
                99.998618767, 57.315287686, 33.507635446, 20.485245400, 13.352150093,
                9.398446256, 7.159343726, 5.847629111, 5.040373300, 4.510023085,
                4.133865248, 3.845523811, 3.608947653, 3.404438557, 3.221134321,
                3.052958154, 2.896432457, 2.749497004, 2.610869025, 2.479696091,
                2.355367441, 2.237411138, 2.125437812, 2.019109694, 1.918123432
        };
        List<ModelResult> results = simulate(rows);
        assertEquals(event.getPeriodCount(), results.size());
        assertArrayEquals(expected, results.stream().mapToDouble(ModelResult::getSimulatedFlow).toArray(), EPS);
        for (int i = 0; i < results.size(); i++) {
            assertEquals(rows.get(i).getTime(), results.get(i).getTime());
        }
    }

    @Test
    void keepsIntermediateResults() {
        List<ModelResult> results = simulate(rows);
        ModelResult firstRain = results.get(8);
        assertEquals(11.39925, firstRain.getEvaporation().getPe(), EPS);
        assertEquals(0.7462181626, firstRain.getRunoff().getTotalRunoff(), EPS);
        assertEquals(25.5057023917, firstRain.getWaterSource().getS(), EPS);
        assertEquals(13.7531361410, firstRain.getBasinRouting().getQIn(), EPS);
        assertEquals(5.6609569360, firstRain.getSimulatedFlow(), EPS);
    }

    @Test
    void carriesStorageAndFlowIntoNextPeriod() {
        List<ModelResult> results = simulate(rows);
        for (int i = 1; i < results.size(); i++) {
            ModelResult previous = results.get(i - 1);
            ModelResult current = results.get(i);
            assertEquals(previous.getRunoff().getW(), current.getEvaporation().getW0(), EPS);
            assertEquals(previous.getWaterSource().getS() + current.getRunoff().getTotalRunoff(),
                    current.getWaterSource().getS() + current.getWaterSource().getTotalOutflow(), EPS);
        }

        InitialState end = results.get(results.size() - 1).getEndState();
        assertEquals(15, end.getWu(), EPS);
        assertEquals(45.7383996309, end.getWl(), EPS);
        assertEquals(0, end.getWd(), EPS);
        assertEquals(35, end.getS(), EPS);
        assertEquals(0.0000203623, end.getQs(), EPS);
        assertEquals(0.0000007313, end.getQi(), EPS);
        assertEquals(1.8212087018, end.getQg(), EPS);
    }

    @Test
    void repeatRunDoesNotChangeInputs() throws Exception {
        List<ModelResult> first = simulate(rows);
        List<ModelResult> second = simulate(rows);
        assertEquals(first, second);
        assertEquals(new InitialState(20.0, 1.8, 0.0, 25.0, 0.5, 3.0, 6.0), event.getInitialState());
        assertEquals(ObservationValidator.readStrict(sample("events/event1.csv"), 6), rows);
        assertEquals(ModelParamsCsvReader.read(sample("params_initial.csv")), params);
        assertEquals(BasinInfoCsvReader.read(sample("basin_info.csv")), basin);
    }

    @Test
    void doesNotUseObservedFlowForSimulation() {
        List<ModelResult> expected = simulate(rows);
        for (Observation row : rows) {
            row.setObservedFlow(null);
        }
        assertEquals(expected, simulate(rows));
    }

    @Test
    void changingRiverWeightOnlyChangesOutletFlow() {
        List<ModelResult> original = simulate(rows);
        params.setX(0.5);
        List<ModelResult> delayed = simulate(rows);
        // KE 等于时段长度、X 为 0.5 时，出流恰好滞后一个时段
        for (int i = 1; i < delayed.size(); i++) {
            assertEquals(original.get(i).getBasinRouting(), delayed.get(i).getBasinRouting());
            assertEquals(original.get(i - 1).getBasinRouting().getQIn(), delayed.get(i).getSimulatedFlow(), EPS);
        }
    }

    @Test
    void supportsOnePeriodAndIndependentStateCopies() {
        List<ModelResult> results = simulate(rows.subList(0, 1));
        assertEquals(1, results.size());
        ModelResult first = results.get(0);
        assertEquals(7.475, first.getSimulatedFlow(), EPS);
        first.getEndState().setWu(0.0);
        assertEquals(15, first.getEndState().getWu(), EPS);
        assertThrows(UnsupportedOperationException.class, results::clear);
    }

    @Test
    void rejectsEmptyInputOrMissingInitialState() {
        assertThrows(IllegalArgumentException.class, () -> simulate(List.of()));
        assertThrows(IllegalArgumentException.class, () -> model.simulate(rows, null, params, basin));
        event.getInitialState().setS(null);
        assertThrows(IllegalArgumentException.class, () -> simulate(rows));
    }

    @Test
    void rejectsInvalidTimes() {
        assertThrows(IllegalArgumentException.class, () -> simulate(List.of(rows.get(0), rows.get(2))));
        assertThrows(IllegalArgumentException.class, () -> simulate(List.of(rows.get(1), rows.get(0))));
        assertThrows(IllegalArgumentException.class, () -> simulate(List.of(rows.get(0), rows.get(0))));
        rows.get(0).setTime(null);
        assertThrows(IllegalArgumentException.class, () -> simulate(rows));
    }

    @Test
    void rejectsMissingRainfallOrEvaporation() {
        rows.get(1).setRainfall(null);
        assertThrows(IllegalArgumentException.class, () -> simulate(rows));
        rows.get(1).setRainfall(0.0);
        rows.get(1).setEvaporation(-999.0);
        assertThrows(IllegalArgumentException.class, () -> simulate(rows));
    }

    @Test
    void rejectsInvalidParamsAtSimulationEntry() {
        params.setWlm(0.0);
        assertThrows(IllegalArgumentException.class, () -> simulate(rows));
        params.setWlm(70.0);
        params.setIm(1.1);
        assertThrows(IllegalArgumentException.class, () -> simulate(rows));
        params.setIm(0.02);
        params.setSm(0.0);
        assertThrows(IllegalArgumentException.class, () -> simulate(rows));
        params.setSm(35.0);
        params.setCg(Double.NaN);
        assertThrows(IllegalArgumentException.class, () -> simulate(rows));
        params.setCg(0.95);
        params.setX(0.51);
        assertThrows(IllegalArgumentException.class, () -> simulate(rows));
    }

    @Test
    void rejectsMissingInitialFlowAndInvalidBasin() {
        event.getInitialState().setQi(null);
        assertThrows(IllegalArgumentException.class, () -> simulate(rows));
        event.getInitialState().setQi(3.0);
        basin.setArea(0.0);
        assertThrows(IllegalArgumentException.class, () -> simulate(rows));
    }

    private List<ModelResult> simulate(List<Observation> observations) {
        return model.simulate(observations, event.getInitialState(), params, basin);
    }

    private Path sample(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/" + name).toURI());
    }
}
