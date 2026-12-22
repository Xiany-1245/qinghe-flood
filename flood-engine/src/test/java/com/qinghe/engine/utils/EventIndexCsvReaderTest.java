package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.FloodEvent;
import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.Observation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EventIndexCsvReaderTest {

    @TempDir
    Path tempDir;

    private Path sample(String name) throws URISyntaxException {
        return Path.of(getClass().getResource("/" + name).toURI());
    }

    @Test
    void separatesCalibrationAndValidation() throws Exception {
        List<FloodEvent> events = EventIndexCsvReader.read(sample("events_index.csv"), 6);
        assertEquals(4, events.size());
        assertEquals(List.of("event1", "event2", "event3"), events.stream()
                .filter(FloodEvent::isCalibration).map(FloodEvent::getEventId).toList());
        assertEquals(List.of("event4"), events.stream()
                .filter(FloodEvent::isValidation).map(FloodEvent::getEventId).toList());
        assertEquals("率定1", events.get(0).getPurpose());
    }

    @Test
    void readsInitialStateForEachEvent() throws Exception {
        List<FloodEvent> events = EventIndexCsvReader.read(sample("events_index.csv"), 6);
        InitialState state = new InitialState(20.0, 1.8, 0.0, 25.0, 0.5, 3.0, 6.0);
        assertEquals(state, events.get(0).getInitialState());
        assertEquals(24.3, events.get(1).getInitialState().getWl());
        assertEquals(39.0, events.get(2).getInitialState().getWl());
    }

    @Test
    void matchesFirstEventObservations() throws Exception {
        int step = BasinInfoCsvReader.read(sample("basin_info.csv")).getStepHours();
        FloodEvent event = EventIndexCsvReader.read(sample("events_index.csv"), step).get(0);
        List<Observation> rows = ObservationValidator.readStrict(sample("events/event1.csv"), step);

        assertEquals(event.getPeriodCount(), rows.size());
        assertEquals(event.getStartTime(), rows.get(0).getTime());
        assertEquals(event.getEndTime(), rows.get(rows.size() - 1).getTime());
        assertEquals(event.getTotalRainfall(), rows.stream().mapToDouble(Observation::getRainfall).sum(), 1e-6);
        double peak = rows.stream().mapToDouble(Observation::getObservedFlow).max().orElseThrow();
        assertEquals(event.getObservedPeak(), peak);
        assertEquals(peak, rows.get(event.getPeakPeriod() - 1).getObservedFlow());
    }

    @Test
    void acceptsSingleEventWithoutBom() throws Exception {
        List<String> lines = Files.readAllLines(sample("events_index.csv"));
        Path file = Files.write(tempDir.resolve("one.csv"), List.of(
                lines.get(0).replace("\uFEFF", ""), lines.get(1).replace("event1", "test1")));
        List<FloodEvent> events = EventIndexCsvReader.read(file, 6);
        assertEquals(1, events.size());
        assertEquals("test1", events.get(0).getEventId());
    }

    @Test
    void rejectsBadEventIdOrPurpose() throws Exception {
        assertInvalid("event1", "", "场次编号");
        assertInvalid("event2", "event1", "场次编号重复");
        assertInvalid("率定1", "未知", "用途");
    }

    @Test
    void checksTimeRangeAndInterval() throws Exception {
        assertInvalid("2023-06-22", "2023-06-31", "起始时间");
        assertInvalid("2023-07-01 18:00", "2023-07-01 18:30", "起止时间");
        assertInvalid(",40,", ",39,", "时段数");
        Path file = sample("events_index.csv");
        assertThrows(IOException.class, () -> EventIndexCsvReader.read(file, 3));
        assertThrows(IllegalArgumentException.class, () -> EventIndexCsvReader.read(file, 0));
    }

    @Test
    void checksPeakAndRainfall() throws Exception {
        assertInvalid(",14,", ",0,", "洪峰时段序号");
        assertInvalid(",14,", ",41,", "洪峰时段序号");
        assertInvalid("274.1", "-999", "实测洪峰");
        assertInvalid("104.0", "abc", "面雨量合计");
    }

    @Test
    void rejectsMissingOrInvalidState() throws Exception {
        assertInvalid("初始QI(m³/s)", "其他", "表头");
        assertInvalid(",1.8,", ",,", "初始WL");
        assertInvalid(",25.0,", ",NaN,", "初始S");
        assertInvalid(",0.5,", ",-1,", "初始QS");
    }

    private void assertInvalid(String original, String replacement, String message) throws Exception {
        String csv = Files.readString(sample("events_index.csv"));
        assertTrue(csv.contains(original));
        Path file = Files.writeString(tempDir.resolve("bad.csv"), csv.replace(original, replacement));
        IOException error = assertThrows(IOException.class, () -> EventIndexCsvReader.read(file, 6));
        assertTrue(error.getMessage().contains(message), error::getMessage);
    }
}
