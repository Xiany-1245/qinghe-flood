package com.qinghe.engine.calibration;

import com.qinghe.engine.CalibrationRunner;
import com.qinghe.engine.model.XajModel;
import com.qinghe.engine.pojo.CalibrationResult;
import com.qinghe.engine.pojo.EventSimulation;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.ModelParams.ParameterRange;
import com.qinghe.engine.utils.ModelParamsCsvReader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CoordinateSearchCalibratorTest {

    private CalibrationBatch batch;
    private Map<String, ParameterRange> ranges;
    private Path directory;
    private Path initialFile;

    @BeforeEach
    void setUp() throws Exception {
        initialFile = Path.of(getClass().getResource("/params_initial.csv").toURI());
        directory = initialFile.getParent();
        batch = CalibrationBatch.load(directory, new XajModel());
        ranges = ModelParamsCsvReader.readRanges(initialFile);
    }

    @Test
    void improvesMeanDcOnCalibrationEvents() throws Exception {
        CalibrationResult result = new CoordinateSearchCalibrator(2, 6, 42).calibrate(batch, ranges);
        assertEquals(List.of("event1", "event2", "event3"),
                result.getAfter().stream().map(EventSimulation::getEventId).toList());
        double before = CalibrationResult.meanDc(result.getBefore());
        double after = CalibrationResult.meanDc(result.getAfter());
        assertEquals(0.7681551464, before, 1e-8);
        assertTrue(after > before);
        assertEquals(batch.simulate(ModelParamsCsvReader.read(initialFile)),
                result.getBefore());
    }

    @Test
    void respectsCsvRangesAndRoutingConstraints() throws Exception {
        CalibrationResult result = new CoordinateSearchCalibrator(3, 5, 7).calibrate(batch, ranges);
        assertEquals(ranges.keySet(), result.getValues().keySet());
        ranges.forEach((name, range) -> {
            double value = result.getValues().get(name);
            assertTrue(value >= range.min() && value <= range.max(), name);
        });
        double ke = result.getValues().get("KE");
        double x = result.getValues().get("X");
        double halfStep = batch.getStepHours() / 2.0;
        assertTrue(ke * x <= halfStep && halfStep <= ke * (1 - x));
    }

    @Test
    void repeatsWithSameSeed() throws Exception {
        Calibrator calibrator = new CoordinateSearchCalibrator(3, 4, 2026);
        CalibrationResult first = calibrator.calibrate(batch, ranges);
        CalibrationResult second = calibrator.calibrate(batch, ranges);
        assertEquals(first.getValues(), second.getValues());
        assertEquals(first.getAfter(), second.getAfter());
    }

    @Test
    void replaysExportedParameters(@TempDir Path temp) throws Exception {
        Calibrator calibrator = new CoordinateSearchCalibrator(2, 4, 2026);
        CalibrationRunner runner = new CalibrationRunner(new XajModel(), calibrator);
        Path file = temp.resolve("params_calibrated.csv");
        CalibrationResult result = runner.run(directory, file);
        ModelParams saved = ModelParamsCsvReader.read(file);
        assertEquals(result.getAfter(), batch.simulate(saved));
        assertThrows(FileAlreadyExistsException.class, () -> runner.run(directory, file));
    }

    @Test
    void runnerCanUseAnotherCalibrator(@TempDir Path temp) throws Exception {
        Calibrator keepInitial = (data, bounds) -> {
            Map<String, Double> values = new LinkedHashMap<>();
            bounds.forEach((name, range) -> values.put(name, range.initial()));
            List<EventSimulation> events = data.simulate(ModelParams.from(values));
            return new CalibrationResult(values, events, events);
        };
        Path output = temp.resolve("unchanged.csv");
        CalibrationRunner runner = new CalibrationRunner(new XajModel(), keepInitial);
        CalibrationResult result = runner.run(directory, output);
        assertEquals(result.getBefore(), result.getAfter());
        assertEquals(ModelParamsCsvReader.read(initialFile), ModelParamsCsvReader.read(output));
    }

    @Test
    void rejectsInvalidSearchSettings() {
        assertThrows(IllegalArgumentException.class, () ->
                new CoordinateSearchCalibrator(0, 10, 42).calibrate(batch, ranges));
        assertThrows(IllegalArgumentException.class, () ->
                new CoordinateSearchCalibrator(2, 0, 42).calibrate(batch, ranges));
    }
}
