package com.qinghe.engine.model;

import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.ModelResult.EvaporationResult;
import com.qinghe.engine.pojo.ModelResult.RunoffResult;
import com.qinghe.engine.pojo.ModelResult.WaterSourceResult;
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

class WaterSourceModelTest {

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

        double initialS = state.getS();
        double sumRunoff = 0;
        double sumRs = 0;
        double sumRi = 0;
        double sumRg = 0;
        for (int i = 0; i < rows.size(); i++) {
            EvaporationResult evaporation = EvaporationModel.calculate(rows.get(i), state, params);
            RunoffResult runoff = RunoffModel.calculate(evaporation, params);
            WaterSourceResult result = WaterSourceModel.calculate(runoff, state.getS(), params);

            assertEquals(state.getS() + runoff.getTotalRunoff(), result.getS() + result.getTotalOutflow(),
                    EPS, "第 " + (i + 1) + " 个时段水量不平衡");
            assertTrue(result.getS() >= 0 && result.getS() <= params.getSm());
            assertTrue(result.getRs() >= 0 && result.getRi() >= 0 && result.getRg() >= 0);

            if (i == 8) {
                assertSources(result, 0.227985, 0.0097461551, 0.0027846157, 25.5057023917);
            }
            sumRunoff += runoff.getTotalRunoff();
            sumRs += result.getRs();
            sumRi += result.getRi();
            sumRg += result.getRg();
            state.setWu(runoff.getWu());
            state.setWl(runoff.getWl());
            state.setWd(runoff.getWd());
            state.setS(result.getS());
        }

        assertEquals(7.4546409208, sumRs, EPS);
        assertEquals(3.3286590154, sumRi, EPS);
        assertEquals(0.9510454330, sumRg, EPS);
        assertEquals(35, state.getS(), EPS);
        assertEquals(initialS + sumRunoff, sumRs + sumRi + sumRg + state.getS(), EPS);
    }

    @Test
    void keepsStorageWithoutRunoff() {
        assertSources(calculate(0, 0, 25), 0, 0, 0, 25);
    }

    @Test
    void directRunoffBypassesStorage() {
        RunoffResult runoff = RunoffResult.builder().rim(1.5).overflow(2).build();
        assertSources(WaterSourceModel.calculate(runoff, 10, params), 3.5, 0, 0, 10);
    }

    @Test
    void addsDirectRunoffOnlyOnce() {
        RunoffResult runoff = RunoffResult.builder()
                .perviousRunoff(10).fr(0.5).rim(1.5).overflow(2).build();
        WaterSourceResult result = WaterSourceModel.calculate(runoff, 25, params);
        WaterSourceResult base = calculate(10, 0.5, 25);
        assertSources(result, base.getRs() + 3.5, base.getRi(), base.getRg(), base.getS());
    }

    @Test
    void partiallyFillsFreeWaterStorage() {
        params.setSm(20.0);
        params.setEx(1.0);
        assertSources(calculate(10, 0.5, 0), 0.625, 0, 0, 9.375);
    }

    @Test
    void reachesCapacityAtCurveBoundary() {
        params.setSm(20.0);
        params.setEx(1.0);
        assertSources(calculate(40, 1, 0), 20, 0, 0, 20);
    }

    @Test
    void scalesInterflowAndGroundwaterTogether() {
        // 自由水已满，总出流只有 1 mm，壤中流与地下径流按 7:2 分配
        assertSources(calculate(1, 1, 35), 0, 7.0 / 9, 2.0 / 9, 35);
    }

    @Test
    void returnsExcessStorageToSurface() {
        // 20 mm 入流中有 5 mm 按曲线出流，剩余 15 mm 溢到地表
        assertSources(calculate(20, 0.25, 35), 16.0625, 3.0625, 0.875, 35);
    }

    @Test
    void limitsInitialStorageAfterParameterChange() {
        params.setSm(15.0);
        assertSources(calculate(0, 0, 25), 0, 0, 0, 15);
        assertSources(calculate(0, 0, -1), 0, 0, 0, 0);
    }

    @Test
    void rejectsInvalidInputs() {
        assertThrows(IllegalArgumentException.class, () -> calculate(-1, 0.5, 10));
        assertThrows(IllegalArgumentException.class, () -> calculate(1, 1.1, 10));
        assertThrows(IllegalArgumentException.class, () -> calculate(1, 0.5, Double.NaN));
        params.setSm(0.0);
        assertThrows(IllegalArgumentException.class, () -> calculate(1, 0.5, 10));
    }

    private WaterSourceResult calculate(double r, double fr, double s) {
        RunoffResult runoff = RunoffResult.builder().perviousRunoff(r).fr(fr).build();
        return WaterSourceModel.calculate(runoff, s, params);
    }

    private void assertSources(WaterSourceResult result, double rs, double ri, double rg, double s) {
        assertEquals(rs, result.getRs(), EPS);
        assertEquals(ri, result.getRi(), EPS);
        assertEquals(rg, result.getRg(), EPS);
        assertEquals(s, result.getS(), EPS);
    }

    private Path sample(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/" + name).toURI());
    }
}
