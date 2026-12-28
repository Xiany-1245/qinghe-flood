package com.qinghe.server.batch;

import com.qinghe.server.service.BatchImportService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class BatchImportIT {
    private static final Path EVENTS = Path.of("../flood-engine/src/test/resources/events");
    @Autowired BatchImportService service;
    @Autowired JdbcTemplate db;
    private long eventId;

    @BeforeEach
    void findEvent() {
        eventId = db.queryForObject("""
                SELECT e.id FROM flood_event e JOIN basin b ON e.basin_id=b.id
                WHERE b.code='QINGHE' AND e.code='event1'
                """, Long.class);
    }

    @ParameterizedTest
    @CsvSource({"event1.csv,READY", "event1_缺测.csv,BLOCKED", "event1_负值.csv,DEGRADED", "event1_乱序.csv,BLOCKED"})
    void importSample(String name, String status) throws Exception {
        var batch = service.importCsv(eventId, name, Files.readAllBytes(EVENTS.resolve(name)));
        assertEquals(status, batch.status());
        long id = batch.batchId();
        assertEquals(40, db.queryForObject("SELECT COUNT(*) FROM observation WHERE batch_id=?", Integer.class, id));
        assertEquals(240, db.queryForObject("""
                SELECT COUNT(*) FROM station_rain r JOIN observation o ON r.obs_id=o.id WHERE o.batch_id=?
                """, Integer.class, id));
        var issues = db.queryForList("""
                SELECT CONCAT(field_name, ':', kind, ':', raw_value) FROM quality_issue WHERE batch_id=?
                """, String.class, id);
        assertEquals(batch.issueCount(), issues.size());
        switch (name) {
            case "event1.csv" -> assertTrue(issues.isEmpty());
            case "event1_缺测.csv" -> {
                assertTrue(issues.contains("BS:MISSING:"));
                assertTrue(issues.contains("EM:MISSING:-999.0"));
                assertEquals(1, batch.blockingCount());
            }
            case "event1_负值.csv" -> assertTrue(issues.contains("LT:NEGATIVE:-2.5"));
            case "event1_乱序.csv" -> assertTrue(issues.stream().anyMatch(s -> s.startsWith("time:TIME:")));
        }
    }

    @Test
    void rejectMissingColumnAndBrokenRowWithoutPartialWrites() throws Exception {
        String csv = Files.readString(EVENTS.resolve("event1.csv"));
        for (String broken : new String[]{"", csv.replace("时间,", ""), csv.stripTrailing() + "\n1,2"}) {
            var batch = service.importCsv(eventId, "broken.csv", broken.getBytes(UTF_8));
            assertEquals("REJECTED", batch.status());
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM observation WHERE batch_id=?",
                    Integer.class, batch.batchId()));
            assertEquals(1, batch.issueCount());
        }
    }

    @Test
    void recoverRainOnlyWhenAllStationsAreValid() throws Exception {
        String csv = Files.readString(EVENTS.resolve("event1.csv"))
                .replace("00:00,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.797", "00:00,10,0,0,0,0,0,,0.797");
        var batch = service.importCsv(eventId, "rain.csv", csv.getBytes(UTF_8));
        assertEquals("DEGRADED", batch.status());
        assertEquals(2.2, db.queryForObject("SELECT rain_mm FROM observation WHERE batch_id=? AND line_no=2",
                Double.class, batch.batchId()), 1e-9);
        String missing = csv.replace("00:00,10,", "00:00,,");
        assertEquals("BLOCKED", service.importCsv(eventId, "missing.csv", missing.getBytes(UTF_8)).status());
    }
}
