package com.qinghe.engine.model;

import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.ModelResult.BasinRoutingResult;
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

class BasinRoutingModelTest {

    private static final double EPS = 1e-9;
    private final BasinInfo basin = new BasinInfo();
    private final ModelParams params = new ModelParams();
    private final InitialState state = new InitialState();

    @BeforeEach
    void setUp() {
        // 这个流域每时段 1 mm 对应 10 m³/s
        basin.setArea(216.0);
        basin.setStepHours(6);
        params.setCs(0.6);
        params.setCi(0.75);
        params.setCg(0.9);
        state.setQs(5.0);
        state.setQi(8.0);
        state.setQg(10.0);
    }

    @Test
    void routesThreeSourcesSeparately() {
        BasinRoutingResult result = calculate(2, 3, 4);
        assertFlow(result, 11, 13.5, 13);
        assertEquals(37.5, result.getQIn(), EPS);
        assertEquals(5.0, state.getQs());
        assertEquals(8.0, state.getQi());
        assertEquals(10.0, state.getQg());
    }

    @Test
    void continuesRecessionWithoutNewRunoff() {
        BasinRoutingResult first = calculate(0, 0, 0);
        assertFlow(first, 3, 6, 9);
        state.setQs(first.getQs());
        state.setQi(first.getQi());
        state.setQg(first.getQg());
        assertFlow(calculate(0, 0, 0), 1.8, 4.5, 8.1);
    }

    @Test
    void keepsSteadyFlowWhenInflowEqualsOutflow() {
        assertFlow(calculate(0.5, 0.8, 1), 5, 8, 10);
    }

    @Test
    void convertsDepthUsingAreaAndStepHours() {
        basin.setArea(432.0);
        assertFlow(calculate(2, 3, 4), 19, 21, 17);
        basin.setStepHours(12);
        assertFlow(calculate(2, 3, 4), 11, 13.5, 13);
    }

    @Test
    void handlesCoefficientLimits() {
        params.setCs(0.0);
        params.setCi(1.0);
        assertFlow(calculate(2, 3, 4), 20, 8, 13);
    }

    @Test
    void rejectsInvalidBasinInfo() {
        basin.setStepHours(0);
        assertThrows(IllegalArgumentException.class, () -> calculate(1, 1, 1));
        basin.setStepHours(6);
        basin.setArea(Double.NaN);
        assertThrows(IllegalArgumentException.class, () -> calculate(1, 1, 1));
    }

    @Test
    void rejectsInvalidCoefficients() {
        params.setCs(-0.1);
        assertThrows(IllegalArgumentException.class, () -> calculate(1, 1, 1));
        params.setCs(0.6);
        params.setCi(1.1);
        assertThrows(IllegalArgumentException.class, () -> calculate(1, 1, 1));
        params.setCi(0.75);
        params.setCg(null);
        assertThrows(IllegalArgumentException.class, () -> calculate(1, 1, 1));
    }

    @Test
    void rejectsInvalidDepthOrPreviousFlow() {
        assertThrows(IllegalArgumentException.class, () -> calculate(-1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> calculate(0, Double.NaN, 0));
        state.setQg(null);
        assertThrows(IllegalArgumentException.class, () -> calculate(0, 0, 0));
        state.setQg(-1.0);
        assertThrows(IllegalArgumentException.class, () -> calculate(0, 0, 0));
    }

    @Test
    void checksEvent1Inflow() throws Exception {
        BasinInfo info = BasinInfoCsvReader.read(sample("basin_info.csv"));
        ModelParams initial = ModelParamsCsvReader.read(sample("params_initial.csv"));
        int step = info.getStepHours();
        InitialState current = EventIndexCsvReader.read(sample("events_index.csv"), step).get(0).getInitialState();
        List<Observation> rows = ObservationValidator.readStrict(sample("events/event1.csv"), step);
        assertEquals(40, rows.size());

        double u = info.getArea() / (3.6 * step);
        double peak = 0;
        int peakPeriod = 0;
        for (int i = 0; i < rows.size(); i++) {
            EvaporationResult evaporation = EvaporationModel.calculate(rows.get(i), current, initial);
            RunoffResult runoff = RunoffModel.calculate(evaporation, initial);
            WaterSourceResult source = WaterSourceModel.calculate(runoff, current.getS(), initial);
            BasinRoutingResult flow = BasinRoutingModel.calculate(source, current, initial, info);

            assertBalance(source.getRs(), current.getQs(), flow.getQs(), initial.getCs(), u);
            assertBalance(source.getRi(), current.getQi(), flow.getQi(), initial.getCi(), u);
            assertBalance(source.getRg(), current.getQg(), flow.getQg(), initial.getCg(), u);
            if (i == 0) {
                assertFlow(flow, 0.275, 1.5, 5.7);
            } else if (i == 8) {
                assertFlow(flow, 9.5016776833, 0.4570702598, 3.7943881979);
            }
            if (flow.getQIn() > peak) {
                peak = flow.getQIn();
                peakPeriod = i + 1;
            }

            current.setWu(runoff.getWu());
            current.setWl(runoff.getWl());
            current.setWd(runoff.getWd());
            current.setS(source.getS());
            current.setQs(flow.getQs());
            current.setQi(flow.getQi());
            current.setQg(flow.getQg());
        }

        assertEquals(12, peakPeriod);
        assertEquals(266.6717956931, peak, EPS);
        assertEquals(1.8212297953, current.getQs() + current.getQi() + current.getQg(), EPS);
    }

    private void assertBalance(double depth, double previous, double flow, double c, double u) {
        // 入流深 = 出流深 + 线性水库蓄水变化
        double change = c / (1 - c) * (flow - previous) / u;
        assertEquals(depth, flow / u + change, EPS);
    }

    private BasinRoutingResult calculate(double rs, double ri, double rg) {
        WaterSourceResult source = WaterSourceResult.builder().rs(rs).ri(ri).rg(rg).build();
        return BasinRoutingModel.calculate(source, state, params, basin);
    }

    private void assertFlow(BasinRoutingResult flow, double qs, double qi, double qg) {
        assertEquals(qs, flow.getQs(), EPS);
        assertEquals(qi, flow.getQi(), EPS);
        assertEquals(qg, flow.getQg(), EPS);
    }

    private Path sample(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/" + name).toURI());
    }
}
