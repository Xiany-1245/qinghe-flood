package com.qinghe.engine;

import com.qinghe.engine.model.FloodModel;
import com.qinghe.engine.model.XajModel;
import com.qinghe.engine.pojo.EventSimulation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ValidationRunnerTest {

    @TempDir
    Path directory;
    private Path parameters;
    private Path output;
    private Path index;

    @BeforeEach
    void setUp() throws Exception {
        Path source = Path.of(getClass().getResource("/basin_info.csv").toURI()).getParent();
        Files.copy(source.resolve("basin_info.csv"), directory.resolve("basin_info.csv"));
        Files.createDirectory(directory.resolve("events"));
        Files.copy(source.resolve("events/event1.csv"), directory.resolve("events/event1.csv"));
        parameters = Files.copy(source.resolve("params_initial.csv"), directory.resolve("fixed.csv"));
        output = directory.resolve("comparison.csv");
        index = directory.resolve("events_index.csv");

        // 用已知结果的第一场测试检验流程
        List<String> lines = Files.readAllLines(source.resolve("events_index.csv"));
        Files.write(index, List.of(lines.get(0), lines.get(2), lines.get(1).replace("率定1", "检验")));
    }

    @Test
    void usesFixedParametersAndHidesObservedFlow() throws Exception {
        byte[] original = Files.readAllBytes(parameters);
        FloodModel model = (rows, state, params, basin) -> {
            rows.forEach(row -> assertNull(row.getObservedFlow()));
            return new XajModel().simulate(rows, state, params, basin);
        };
        EventSimulation result = new ValidationRunner(model).run(directory, parameters, output);
        assertEquals("event1", result.getEventId());
        assertEquals(0.8186887435, result.getMetrics().getDc(), 1e-8);
        assertEquals(31.9730507692, result.getMetrics().getRmse(), 1e-8);
        assertArrayEquals(original, Files.readAllBytes(parameters));
        List<String> lines = Files.readAllLines(output);
        assertEquals(41, lines.size());
        String[] first = lines.get(1).split(",");
        assertEquals("2023-06-22 00:00", first[0]);
        assertEquals(7.475, Double.parseDouble(first[2]), 1e-9);
        assertEquals(7.475 - Double.parseDouble(first[1]), Double.parseDouble(first[3]), 1e-9);
    }

    @Test
    void refusesMissingOrAmbiguousValidationEvent() throws Exception {
        ValidationRunner runner = new ValidationRunner(new XajModel());
        String text = Files.readString(index);
        Files.writeString(index, text.replace("检验", "率定1"));
        assertThrows(IOException.class, () -> runner.run(directory, parameters, output));
        Files.writeString(index, text.replace("率定2", "检验"));
        assertThrows(IOException.class, () -> runner.run(directory, parameters, output));
        assertFalse(Files.exists(output));
    }

    @Test
    void doesNotOverwriteParameters() throws Exception {
        ValidationRunner runner = new ValidationRunner(new XajModel());
        byte[] original = Files.readAllBytes(parameters);
        assertThrows(FileAlreadyExistsException.class, () -> runner.run(directory, parameters, parameters));
        assertArrayEquals(original, Files.readAllBytes(parameters));
    }
}
