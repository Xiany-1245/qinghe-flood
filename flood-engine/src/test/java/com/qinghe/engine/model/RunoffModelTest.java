package com.qinghe.engine.model;

import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.ModelResult.EvaporationResult;
import com.qinghe.engine.pojo.ModelResult.RunoffResult;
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

class RunoffModelTest {

    private static final double EPS = 1e-9;
    private ModelParams params;

    @BeforeEach
    void setUp() throws Exception {
        params = ModelParamsCsvReader.read(sample("params_initial.csv"));
    }

    @Test
    void checksEvent1WaterBalance() throws Exception {
        int step = BasinInfoCsvReader.read(sample("basin_info.csv")).getStepHours();
        InitialState state = EventIndexCsvReader.read(sample("events_index.csv"), step).get(0).getInitialState();
        List<Observation> rows = ObservationValidator.readStrict(sample("events/event1.csv"), step);
        assertEquals(40, rows.size());

        double sumR = 0;
        double sumRim = 0;
        double sumPe = 0;
        for (int i = 0; i < rows.size(); i++) {
            EvaporationResult evaporation = EvaporationModel.calculate(rows.get(i), state, params);
            RunoffResult result = RunoffModel.calculate(evaporation, params);
            assertEquals(evaporation.getW0() + evaporation.getPe(), result.getW() + result.getR(),
                    EPS, "第 " + (i + 1) + " 个时段水量不平衡");
            assertTrue(result.getFr() >= 0 && result.getFr() <= 1);

            // 第 9 个时段开始下雨
            if (i == 8) {
                assertEquals(8.8215, evaporation.getW0(), EPS);
                assertEquals(11.39925, evaporation.getPe(), EPS);
                assertEquals(0.5182331626, result.getR(), EPS);
                assertEquals(0.227985, result.getRim(), EPS);
                assertEquals(0.7462181626, result.getTotalRunoff(), EPS);
                assertEquals(0.0454620403, result.getFr(), EPS);
                assertEquals(19.7025168374, result.getW(), EPS);
            }

            sumPe += evaporation.getPe();
            sumR += result.getR();
            sumRim += result.getRim();
            state.setWu(result.getWu());
            state.setWl(result.getWl());
            state.setWd(result.getWd());
        }

        double finalStorage = state.getWu() + state.getWl() + state.getWd();
        assertEquals(19.7746003691, sumR, EPS);
        assertEquals(1.959745, sumRim, EPS);
        assertEquals(60.7383996309, finalStorage, EPS);
        assertEquals(16.8 + sumPe, finalStorage + sumR, EPS);
    }

    @Test
    void reducesStorageWhenEvaporationExceedsRainfall() {
        RunoffResult result = calculate(16.8, -0.59775);
        assertEquals(0, result.getTotalRunoff(), EPS);
        assertEquals(0, result.getFr(), EPS);
        assertEquals(15, result.getWu(), EPS);
        assertEquals(1.20225, result.getWl(), EPS);
        assertEquals(0, result.getWd(), EPS);
    }

    @Test
    void keepsStorageWhenNetRainIsZero() {
        RunoffResult result = calculate(90, 0);
        assertEquals(0, result.getR(), EPS);
        assertEquals(0, result.getRim(), EPS);
        assertEquals(0, result.getFr(), EPS);
        assertEquals(15, result.getWu(), EPS);
        assertEquals(70, result.getWl(), EPS);
        assertEquals(5, result.getWd(), EPS);
    }

    @Test
    void producesMoreRunoffFromWetterSoil() {
        RunoffResult dry = calculate(8.8215, 11.39925);
        RunoffResult wet = calculate(100, 11.39925);
        assertEquals(6.7403248212, wet.getR(), EPS);
        assertTrue(wet.getR() > dry.getR());
        assertTrue(wet.getW() < 110);
    }

    @Test
    void reachesCapacityAtCurveBoundary() {
        // W0 = 0 时 A0 = 0，净雨量恰好等于 WMM
        RunoffResult result = calculate(0, 165);
        assertEquals(55, result.getR(), EPS);
        assertEquals(110, result.getW(), EPS);
        assertEquals(1.0 / 3, result.getFr(), EPS);
    }

    @Test
    void fillsAllLayersDuringHeavyRain() {
        RunoffResult result = calculate(100, 50);
        assertEquals(40, result.getR(), EPS);
        assertEquals(1, result.getRim(), EPS);
        assertEquals(41, result.getTotalRunoff(), EPS);
        assertEquals(0.8, result.getFr(), EPS);
        assertEquals(15, result.getWu(), EPS);
        assertEquals(70, result.getWl(), EPS);
        assertEquals(25, result.getWd(), EPS);
    }

    @Test
    void allNetRainRunsOffWhenSaturated() {
        RunoffResult result = calculate(110, 12);
        assertEquals(12, result.getPerviousRunoff(), EPS);
        assertEquals(1, result.getFr(), EPS);
        assertEquals(110, result.getW(), EPS);
    }

    @Test
    void separatesOverflowFromNewRunoff() {
        RunoffResult rainy = calculate(115, 10);
        assertEquals(5, rainy.getOverflow(), EPS);
        assertEquals(10, rainy.getPerviousRunoff(), EPS);
        assertEquals(15, rainy.getR(), EPS);
        assertEquals(1, rainy.getFr(), EPS);
        assertEquals(110, rainy.getW(), EPS);

        RunoffResult dry = calculate(115, -2);
        assertEquals(5, dry.getR(), EPS);
        assertEquals(0, dry.getPerviousRunoff(), EPS);
        assertEquals(0, dry.getFr(), EPS);
        assertEquals(108, dry.getW(), EPS);
    }

    @Test
    void changingImperviousAreaOnlyAffectsDirectRunoff() {
        RunoffResult original = calculate(25, 20);
        params.setIm(0.0);
        RunoffResult result = calculate(25, 20);
        assertEquals(0, result.getRim(), EPS);
        assertEquals(original.getW(), result.getW(), EPS);
        assertEquals(original.getR(), result.getR(), EPS);
        assertEquals(0.4, original.getTotalRunoff() - result.getTotalRunoff(), EPS);
    }

    @Test
    void rejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> calculate(-1, 10));
        assertThrows(IllegalArgumentException.class, () -> calculate(20, Double.NaN));
        params.setIm(1.1);
        assertThrows(IllegalArgumentException.class, () -> calculate(20, 10));
        params.setIm(0.02);
        params.setB(-0.5);
        assertThrows(IllegalArgumentException.class, () -> calculate(20, 10));
    }

    private RunoffResult calculate(double w0, double pe) {
        EvaporationResult evaporation = EvaporationResult.builder()
                .w0(w0).p(Math.max(pe, 0)).eu(Math.max(-pe, 0)).build();
        return RunoffModel.calculate(evaporation, params);
    }

    private Path sample(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/" + name).toURI());
    }
}
