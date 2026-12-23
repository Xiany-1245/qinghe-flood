package com.qinghe.engine.model;

import com.qinghe.engine.pojo.CalibrationResult;
import com.qinghe.engine.pojo.EventSimulation;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.utils.ModelParamsCsvReader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ParameterCalibratorTest {

    private ParameterCalibrator calibrator;
    private Path directory;
    private Path initialFile;

    @BeforeEach
    void setUp() throws Exception {
        initialFile = Path.of(getClass().getResource("/params_initial.csv").toURI());
        directory = initialFile.getParent();
        calibrator = ParameterCalibrator.load(directory);
    }

    @Test
    void improvesMeanDcOnCalibrationEvents() throws Exception {
        CalibrationResult result = calibrator.calibrate(2, 6, 42);
        assertEquals(List.of("event1", "event2", "event3"),
                result.getAfter().stream().map(EventSimulation::getEventId).toList());
        double before = CalibrationResult.meanDc(result.getBefore());
        double after = CalibrationResult.meanDc(result.getAfter());
        assertEquals(0.7681551464, before, 1e-8);
        assertTrue(after > before);
        assertEquals(CalibrationBatch.load(directory).simulate(ModelParamsCsvReader.read(initialFile)),
                result.getBefore());
    }

    @Test
    void respectsCsvRangesAndRoutingConstraints() throws Exception {
        CalibrationResult result = calibrator.calibrate(3, 5, 7);
        var ranges = ModelParamsCsvReader.readRanges(initialFile);
        assertEquals(ranges.keySet(), result.getValues().keySet());
        ranges.forEach((name, range) -> {
            double value = result.getValues().get(name);
            assertTrue(value >= range.min() && value <= range.max(), name);
        });
        double ke = result.getValues().get("KE");
        double x = result.getValues().get("X");
        double halfStep = CalibrationBatch.load(directory).getStepHours() / 2.0;
        assertTrue(ke * x <= halfStep && halfStep <= ke * (1 - x));
    }

    @Test
    void repeatsWithSameSeed() throws Exception {
        CalibrationResult first = calibrator.calibrate(3, 4, 2026);
        CalibrationResult second = calibrator.calibrate(3, 4, 2026);
        assertEquals(first.getValues(), second.getValues());
        assertEquals(first.getAfter(), second.getAfter());
    }

    @Test
    void replaysExportedParameters(@TempDir Path temp) throws Exception {
        CalibrationResult result = calibrator.calibrate(2, 4, 2026);
        Path file = temp.resolve("params_calibrated.csv");
        calibrator.save(result, file);
        ModelParams saved = ModelParamsCsvReader.read(file);
        assertEquals(result.getAfter(), CalibrationBatch.load(directory).simulate(saved));
        assertThrows(FileAlreadyExistsException.class, () -> calibrator.save(result, file));
    }

    @Test
    void rejectsInvalidSearchSettings() {
        assertThrows(IllegalArgumentException.class, () -> calibrator.calibrate(0, 10, 42));
        assertThrows(IllegalArgumentException.class, () -> calibrator.calibrate(2, 0, 42));
    }
}
