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

class MuskingumModelTest {

    private static final double EPS = 1e-9;
    private BasinInfo basin;
    private ModelParams params;

    @BeforeEach
    void setUp() throws Exception {
        basin = BasinInfoCsvReader.read(sample("basin_info.csv"));
        params = ModelParamsCsvReader.read(sample("params_initial.csv"));
    }

    @Test
    void usesFirstInflowAsInitialOutflow() {
        double[] inflow = {7.475};
        double[] outflow = MuskingumModel.calculate(inflow, params, basin);
        assertArrayEquals(inflow, outflow, EPS);
        assertNotSame(inflow, outflow);
    }

    @Test
    void keepsConstantFlow() {
        double[] inflow = {20, 20, 20, 20, 20};
        assertArrayEquals(inflow, MuskingumModel.calculate(inflow, params, basin), EPS);
    }

    @Test
    void delaysAndReducesPeak() {
        // KE = 6，X = 0.3，时段长 6 h，三个系数分别为 1/6、2/3、1/6
        double[] inflow = {0, 36, 0, 0};
        double[] outflow = MuskingumModel.calculate(inflow, params, basin);
        assertArrayEquals(new double[]{0, 6, 25, 25.0 / 6}, outflow, EPS);
        assertArrayEquals(new double[]{0, 36, 0, 0}, inflow, EPS);
    }

    @Test
    void delaysOneStepWhenWeightIsHalfAndStepEqualsKe() {
        params.setX(0.5);
        double[] inflow = {3, 8, 20, 5};
        assertArrayEquals(new double[]{3, 3, 8, 20}, MuskingumModel.calculate(inflow, params, basin), EPS);
    }

    @Test
    void usesConfiguredTravelTimeAndStep() {
        params.setX(0.0);
        params.setKe(12.0);
        double[] inflow = {0, 10, 0};
        assertArrayEquals(new double[]{0, 2, 3.2}, MuskingumModel.calculate(inflow, params, basin), EPS);
        basin.setStepHours(3);
        assertArrayEquals(new double[]{0, 10.0 / 9, 160.0 / 81},
                MuskingumModel.calculate(inflow, params, basin), EPS);
    }

    @Test
    void rejectsMissingOrInvalidInflow() {
        assertThrows(IllegalArgumentException.class, () -> MuskingumModel.calculate(null, params, basin));
        assertThrows(IllegalArgumentException.class, () -> MuskingumModel.calculate(new double[0], params, basin));
        assertInvalid(-1, 0);
        assertInvalid(1, Double.NaN);
        assertInvalid(1, 2, Double.POSITIVE_INFINITY);
    }

    @Test
    void rejectsInvalidTravelTimeOrStep() {
        params.setKe(0.0);
        assertInvalid(1, 2);
        params.setKe(null);
        assertInvalid(1, 2);
        params.setKe(6.0);
        basin.setStepHours(0);
        assertInvalid(1, 2);
    }

    @Test
    void rejectsInvalidWeight() {
        params.setX(-0.1);
        assertInvalid(1, 2);
        params.setX(0.51);
        assertInvalid(1, 2);
        params.setX(Double.NaN);
        assertInvalid(1, 2);
    }

    @Test
    void checksEvent1OutletFlowAndWaterBalance() throws Exception {
        double[] inflow = event1Inflow();
        double[] outflow = MuskingumModel.calculate(inflow, params, basin);

        assertEquals(40, outflow.length);
        assertEquals(7.475, outflow[0], EPS);
        assertEquals(7.281875, outflow[1], EPS);
        assertEquals(1.9181234324, outflow[39], EPS);

        int peak = 0;
        for (int i = 1; i < outflow.length; i++) {
            assertTrue(Double.isFinite(outflow[i]) && outflow[i] >= 0);
            if (outflow[i] > outflow[peak]) {
                peak = i;
            }

            // 相邻时刻的平均入流减去平均出流，乘以时段长，应等于河段蓄水变化
            double netInflow = (inflow[i - 1] + inflow[i] - outflow[i - 1] - outflow[i]) / 2;
            double change = storage(inflow[i], outflow[i]) - storage(inflow[i - 1], outflow[i - 1]);
            assertEquals(netInflow * basin.getStepHours() * 3600, change, 1e-6, "第 " + (i + 1) + " 个时段水量不平衡");
        }
        assertEquals(14, peak + 1);
        assertEquals(244.1550625465, outflow[peak], EPS);
    }

    private double storage(double inflow, double outflow) {
        double x = params.getX();
        return params.getKe() * 3600 * (x * inflow + (1 - x) * outflow);
    }

    private double[] event1Inflow() throws Exception {
        int step = basin.getStepHours();
        InitialState state = EventIndexCsvReader.read(sample("events_index.csv"), step).get(0).getInitialState();
        List<Observation> rows = ObservationValidator.readStrict(sample("events/event1.csv"), step);
        double[] inflow = new double[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            EvaporationResult evaporation = EvaporationModel.calculate(rows.get(i), state, params);
            RunoffResult runoff = RunoffModel.calculate(evaporation, params);
            WaterSourceResult source = WaterSourceModel.calculate(runoff, state.getS(), params);
            BasinRoutingResult flow = BasinRoutingModel.calculate(source, state, params, basin);
            inflow[i] = flow.getQIn();

            state.setWu(runoff.getWu());
            state.setWl(runoff.getWl());
            state.setWd(runoff.getWd());
            state.setS(source.getS());
            state.setQs(flow.getQs());
            state.setQi(flow.getQi());
            state.setQg(flow.getQg());
        }
        return inflow;
    }

    private void assertInvalid(double... inflow) {
        assertThrows(IllegalArgumentException.class, () -> MuskingumModel.calculate(inflow, params, basin));
    }

    private Path sample(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/" + name).toURI());
    }
}
