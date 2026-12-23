package com.qinghe.engine.calibration;

import com.qinghe.engine.model.FloodModel;
import com.qinghe.engine.model.XajModel;
import com.qinghe.engine.pojo.EventSimulation;
import com.qinghe.engine.pojo.EventSimulation.ForecastMetrics;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.ModelResult;
import com.qinghe.engine.utils.ModelParamsCsvReader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class CalibrationBatchTest {

    private static final double EPS = 1e-7;
    private final FloodModel model = new XajModel();
    private Path directory;
    private ModelParams params;

    @BeforeEach
    void setUp() throws Exception {
        Path file = Path.of(getClass().getResource("/params_initial.csv").toURI());
        directory = file.getParent();
        params = ModelParamsCsvReader.read(file);
    }

    @Test
    void usesSuppliedForecastModel() throws Exception {
        FloodModel constant = (rows, state, parameters, basin) -> rows.stream()
                .map(row -> ModelResult.builder().time(row.getTime()).simulatedFlow(12.5).build())
                .toList();
        List<EventSimulation> events = CalibrationBatch.load(directory, constant).simulate(params);
        assertEquals(3, events.size());
        for (EventSimulation event : events) {
            assertEquals(12.5, event.getPeakFlow(), EPS);
        }
    }

    @Test
    void evaluatesInitialParams() throws Exception {
        CalibrationBatch batch = CalibrationBatch.load(directory, model);
        List<EventSimulation> simulations = batch.simulate(params);

        assertEquals(List.of("event1", "event2", "event3"),
                simulations.stream().map(EventSimulation::getEventId).toList());
        for (EventSimulation simulation : simulations) {
            ForecastMetrics metrics = simulation.getMetrics();
            System.out.printf(Locale.ROOT, "%s  DC=%.4f  RMSE=%.4f  模拟洪峰=%.2f m³/s  第%d时段%n",
                    simulation.getEventId(), metrics.getDc(), metrics.getRmse(),
                    simulation.getPeakFlow(), simulation.getPeakPeriod());
        }

        checkResult(simulations.get(0), 0.8186887435, 31.9730507692, 244.1550625465, 14);
        checkResult(simulations.get(1), 0.7495070830, 114.1608756908, 1007.2509648898, 16);
        checkResult(simulations.get(2), 0.7362696127, 94.1795653253, 786.4981697076, 14);
    }

    @Test
    void selectsEventsByPurposeBeforeReadingFiles(@TempDir Path temp) throws Exception {
        List<String> lines = Files.readAllLines(directory.resolve("events_index.csv"));
        // 只保留第二场的观测文件，检验场排在最前面
        prepare(temp, List.of(lines.get(0), lines.get(4), lines.get(2), lines.get(1).replace("率定1", "检验")));
        Files.copy(directory.resolve("events/event2.csv"), temp.resolve("events/event2.csv"));

        List<EventSimulation> results = CalibrationBatch.load(temp, model).simulate(params);
        assertEquals(1, results.size());
        assertEquals("event2", results.get(0).getEventId());
        assertEquals(0.7495070830, results.get(0).getMetrics().getDc(), EPS);
    }

    @Test
    void repeatedRunsStartFromEachEventsInitialState() throws Exception {
        CalibrationBatch batch = CalibrationBatch.load(directory, model);
        List<EventSimulation> initial = batch.simulate(params);
        double original = params.getX();
        params.setX(0.1);
        List<EventSimulation> changed = batch.simulate(params);
        for (int i = 0; i < initial.size(); i++) {
            assertNotEquals(initial.get(i).getMetrics(), changed.get(i).getMetrics());
        }
        params.setX(original);
        assertEquals(initial, batch.simulate(params));
    }

    @Test
    void rejectsWrongObservationFile(@TempDir Path temp) throws Exception {
        List<String> lines = Files.readAllLines(directory.resolve("events_index.csv"));
        prepare(temp, List.of(lines.get(0), lines.get(1)));
        Files.copy(directory.resolve("events/event2.csv"), temp.resolve("events/event1.csv"));

        IOException error = assertThrows(IOException.class, () -> CalibrationBatch.load(temp, model));
        assertTrue(error.getMessage().contains("event1"));
    }

    @Test
    void rejectsValidationOnlyIndex(@TempDir Path temp) throws Exception {
        List<String> lines = Files.readAllLines(directory.resolve("events_index.csv"));
        prepare(temp, List.of(lines.get(0), lines.get(4)));
        IOException error = assertThrows(IOException.class, () -> CalibrationBatch.load(temp, model));
        assertTrue(error.getMessage().contains("没有率定场次"));
    }

    private void prepare(Path temp, List<String> index) throws IOException {
        Files.copy(directory.resolve("basin_info.csv"), temp.resolve("basin_info.csv"));
        Files.write(temp.resolve("events_index.csv"), index);
        Files.createDirectory(temp.resolve("events"));
    }

    private void checkResult(EventSimulation result, double dc, double rmse, double peak, int period) {
        assertEquals(40, result.getResults().size());
        assertEquals(dc, result.getMetrics().getDc(), EPS);
        assertEquals(rmse, result.getMetrics().getRmse(), EPS);
        assertEquals(peak, result.getPeakFlow(), EPS);
        assertEquals(period, result.getPeakPeriod());
    }
}
