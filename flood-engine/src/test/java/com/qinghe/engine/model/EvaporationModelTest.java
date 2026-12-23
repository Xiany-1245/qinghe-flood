package com.qinghe.engine.model;

import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.ModelResult.EvaporationResult;
import com.qinghe.engine.utils.BasinInfoCsvReader;
import com.qinghe.engine.utils.EventIndexCsvReader;
import com.qinghe.engine.utils.ModelParamsCsvReader;
import com.qinghe.engine.utils.ObservationValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URISyntaxException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class EvaporationModelTest {

    private static final double EPS = 1e-9;
    private final ModelParams params = new ModelParams();

    @BeforeEach
    void setUp() {
        params.setK(1.0);
        params.setC(0.2);
        params.setWum(15.0);
        params.setWlm(50.0);
        params.setWdm(25.0);
    }

    @Test
    void checksFirstPeriodOfEvent1() throws Exception {
        int step = BasinInfoCsvReader.read(sample("basin_info.csv")).getStepHours();
        ModelParams initial = ModelParamsCsvReader.read(sample("params_initial.csv"));
        InitialState state = EventIndexCsvReader.read(sample("events_index.csv"), step).get(0).getInitialState();
        Observation first = ObservationValidator.readStrict(sample("events/event1.csv"), step).get(0);

        EvaporationResult result = EvaporationModel.calculate(first, state, initial);

        assertEquals(20.0, state.getWu());
        assertEquals(16.8, result.getW0(), EPS);
        assertEquals(0.59775, result.getEp(), EPS);
        assertLayers(result, 0.59775, 0, 0);
        assertEquals(-0.59775, result.getPe(), EPS);
        assertEquals(14.40225, result.getWu(), EPS);
        assertEquals(1.8, result.getWl(), EPS);
        assertEquals(0.0, result.getWd(), EPS);
    }

    @Test
    void usesRainAndUpperStorageFirst() {
        EvaporationResult result = calculate(2, 5, 3, 25, 10);
        assertLayers(result, 5, 0, 0);
        assertEquals(0, result.getWu(), EPS);
    }

    @Test
    void keepsExcessRainForRunoff() {
        EvaporationResult result = calculate(30, 2, 15, 20, 10);
        assertLayers(result, 2, 0, 0);
        assertEquals(45, result.getW0(), EPS);
        assertEquals(43, result.getWu(), EPS);
        assertEquals(28, result.getPe(), EPS);
    }

    @Test
    void usesLowerLayerMoistureRatio() {
        // 剩余蒸散发能力为 4，下层蓄水量为容量的一半
        EvaporationResult result = calculate(1, 6, 1, 25, 10);
        assertLayers(result, 2, 2, 0);
        assertEquals(23, result.getWl(), EPS);
    }

    @Test
    void usesCoefficientWhenLowerLayerIsDry() {
        assertLayers(calculate(0, 6, 1, 4, 10), 1, 1, 0);
    }

    @Test
    void checksLowerLayerThresholds() {
        assertLayers(calculate(0, 5, 0, 10, 8), 0, 1, 0);
        assertLayers(calculate(0, 5, 0, 1, 8), 0, 1, 0);
    }

    @Test
    void drawsRemainingWaterFromDeepLayer() {
        EvaporationResult result = calculate(0, 6, 1, 0.4, 3);
        assertLayers(result, 1, 0.4, 0.6);
        assertEquals(0, result.getWl(), EPS);
        assertEquals(2.4, result.getWd(), EPS);
    }

    @Test
    void limitsEvaporationToAvailableWater() {
        assertLayers(calculate(0, 6, 1, 0.4, 0.2), 1, 0.4, 0.2);
        assertLayers(calculate(0, 60, 0, 25, 10), 0, 25, 0);
        assertLayers(calculate(0, 5, 0, 0, 0), 0, 0, 0);
    }

    @Test
    void capsInitialStorageBeforeRain() {
        EvaporationResult result = calculate(0, 0, 20, 60, 30);
        assertLayers(result, 0, 0, 0);
        assertEquals(15, result.getWu(), EPS);
        assertEquals(50, result.getWl(), EPS);
        assertEquals(25, result.getWd(), EPS);
    }

    @Test
    void rejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> calculate(-1, 1, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> calculate(0, Double.NaN, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> calculate(0, 1, -1, 0, 0));
        params.setWlm(0.0);
        assertThrows(IllegalArgumentException.class, () -> calculate(0, 1, 0, 0, 0));
    }

    private EvaporationResult calculate(double p, double em, double wu, double wl, double wd) {
        Observation observation = new Observation();
        observation.setRainfall(p);
        observation.setEvaporation(em);
        InitialState state = new InitialState();
        state.setWu(wu);
        state.setWl(wl);
        state.setWd(wd);
        return EvaporationModel.calculate(observation, state, params);
    }

    private void assertLayers(EvaporationResult result, double eu, double el, double ed) {
        assertEquals(eu, result.getEu(), EPS);
        assertEquals(el, result.getEl(), EPS);
        assertEquals(ed, result.getEd(), EPS);
        assertEquals(eu + el + ed, result.getE(), EPS);

        // 期初蓄水 + 降雨 = 蒸散发 + 剩余水量
        double water = result.getWu() + result.getWl() + result.getWd();
        assertEquals(result.getW0() + result.getP(), result.getE() + water, EPS);
    }

    private Path sample(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/" + name).toURI());
    }
}
