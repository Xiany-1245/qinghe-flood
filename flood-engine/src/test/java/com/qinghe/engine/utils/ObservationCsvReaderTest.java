package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.Observation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ObservationCsvReaderTest {

    private static final String HEADER =
            "时间,P_青岭(mm),P_石林(mm),P_溪口(mm),P_龙潭(mm),P_白沙(mm),P_梅溪(mm),面雨量P(mm),蒸发皿EM(mm),实测流量Q(m3/s)";
    private static final String ROW = "2023-06-24 12:00,39.8,33.1,40.8,30.9,33.7,30.4,35.0,1.869,68.6";

    @TempDir
    Path tempDir;

    @Test
    void readsFirstFloodEvent() throws Exception {
        Path file = Path.of(getClass().getResource("/events/event1.csv").toURI());
        List<Observation> rows = ObservationCsvReader.read(file);

        assertEquals(40, rows.size());
        assertEquals(LocalDateTime.of(2023, 6, 22, 0, 0), rows.get(0).getTime());
        assertEquals(LocalDateTime.of(2023, 7, 1, 18, 0), rows.get(39).getTime());
        assertEquals(104.0, rows.stream().mapToDouble(Observation::getRainfall).sum(), 1e-9);

        Observation row = rows.get(10);
        assertEquals(LocalDateTime.of(2023, 6, 24, 12, 0), row.getTime());
        assertEquals(39.8, row.getQingling());
        assertEquals(33.1, row.getShilin());
        assertEquals(40.8, row.getXikou());
        assertEquals(30.9, row.getLongtan());
        assertEquals(33.7, row.getBaisha());
        assertEquals(30.4, row.getMeixi());
        assertEquals(35.0, row.getRainfall());
        assertEquals(1.869, row.getEvaporation());
        assertEquals(68.6, row.getObservedFlow());
    }

    @Test
    void distinguishesMissingValuesFromZero() throws IOException {
        String data = "2023-06-26 00:00,0,0,0,0,,0,0,-999.0,149.7";
        Observation row = readText(HEADER, data).get(0);
        assertNull(row.getBaisha());
        assertNull(row.getEvaporation());
        assertEquals(0.0, row.getRainfall());
        assertEquals(149.7, row.getObservedFlow());
    }

    @Test
    void followsHeaderNamesAndPreservesDataForQualityChecks() throws IOException {
        String header = HEADER.replace("P_青岭(mm),P_石林(mm)", "P_石林(mm),P_青岭(mm)");
        List<Observation> rows = readText(header, ROW + "\n" + ROW.replace("12:00", "06:00").replace("35.0", "-2.0"));
        assertEquals(33.1, rows.get(0).getQingling());
        assertEquals(39.8, rows.get(0).getShilin());
        assertEquals(6, rows.get(1).getTime().getHour());
        assertEquals(-2.0, rows.get(1).getRainfall());
    }

    @Test
    void reportsMissingColumn() {
        IOException error = assertThrows(IOException.class,
                () -> readText(HEADER.replace("面雨量P(mm)", "其他列"), ROW));
        assertTrue(error.getMessage().contains("面雨量P(mm)"));
    }

    @Test
    void rejectsInvalidDateAndIncompleteRecord() {
        assertThrows(IOException.class, () -> readText(HEADER, ROW.replace("06-24", "02-30")));
        assertThrows(IOException.class, () -> readText(HEADER, "2023-06-24 12:00,39.8"));
        assertThrows(IOException.class, () -> readText(HEADER, ""));
    }

    @Test
    void reportsInvalidNumberWithRowAndColumn() {
        for (String invalid : List.of("abc", "NaN", "Infinity")) {
            IOException error = assertThrows(IOException.class,
                    () -> readText(HEADER, ROW.replace("1.869", invalid)));
            assertTrue(error.getMessage().contains("第 2 行"));
            assertTrue(error.getMessage().contains("蒸发皿EM(mm)"));
        }
    }

    private List<Observation> readText(String header, String data) throws IOException {
        Path file = Files.writeString(tempDir.resolve("test.csv"), header + "\n" + data);
        return ObservationCsvReader.read(file);
    }
}
