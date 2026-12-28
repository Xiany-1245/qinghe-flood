package com.qinghe.server.batch;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.server.mapper.UserMapper;
import com.qinghe.server.service.BatchImportService;
import com.qinghe.server.utils.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
class BatchQualityIT {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired BatchImportService imports;
    @Autowired UserMapper users;
    @Autowired JwtUtils jwt;
    @Autowired ObjectMapper json;

    private long load(String name) throws Exception {
        long event = db.queryForObject("""
                SELECT e.id FROM flood_event e JOIN basin b ON b.id=e.basin_id
                WHERE b.code='QINGHE' AND e.code='event1'
                """, Long.class);
        return imports.importCsv(event, name, Files.readAllBytes(
                Path.of("../flood-engine/src/test/resources/events", name))).batchId();
    }

    private MockHttpServletRequestBuilder request(long id, String action, String user, String key) {
        return post("/api/v1/batches/" + id + "/" + action)
                .header("Authorization", "Bearer " + jwt.generate(users.find(user)))
                .header("Idempotency-Key", key).contentType("application/json");
    }

    private MockHttpServletRequestBuilder correct(long id, String body) {
        return request(id, "corrections", "forecaster", UUID.randomUUID().toString()).content(body);
    }

    private MockHttpServletRequestBuilder check(long id) {
        return request(id, "checks", "forecaster", UUID.randomUUID().toString());
    }

    private int messages(long id) {
        return db.queryForObject("SELECT COUNT(*) FROM inbox WHERE body ->> '$.batchId' = ?",
                Integer.class, Long.toString(id));
    }

    @Test
    void correctMissingValuesAndKeepHistory() throws Exception {
        long id = load("event1_缺测.csv");
        int sent = messages(id);
        assertTrue(sent > 0);
        mvc.perform(check(id)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("BLOCKED"));
        String key = UUID.randomUUID().toString();
        String body = """
                {"reason":"蒸发皿记录复核","changes":[{"lineNo":30,"field":"EM","value":0.743}]}
                """;
        var correction = request(id, "corrections", "forecaster", key).content(body);
        var first = mvc.perform(correction).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEGRADED"))
                .andExpect(jsonPath("$.blockingCount").value(0)).andExpect(jsonPath("$.issueCount").value(1))
                .andReturn().getResponse();
        mvc.perform(correction).andExpect(content().bytes(first.getContentAsByteArray()));
        assertEquals("-999.0", db.queryForObject("""
                SELECT raw_row ->> '$.cells[8]' FROM observation WHERE batch_id=? AND line_no=30
                """, String.class, id));
        assertEquals(0.743, db.queryForObject("SELECT em_mm FROM observation WHERE batch_id=? AND line_no=30",
                Double.class, id));
        String log = db.queryForObject("""
                SELECT detail FROM audit_log WHERE object_key=? AND action_code='BATCH_CORRECT'
                  AND reason='蒸发皿记录复核' AND actor_id=(SELECT id FROM sys_user WHERE username='forecaster')
                """, String.class, Long.toString(id));
        assertEquals("-999.0", json.readTree(log).at("/before/30:蒸发皿EM(mm)").asText());
        assertEquals(0.743, json.readTree(log).at("/request/changes/0/value").asDouble());

        long station = db.queryForObject("""
                SELECT s.id FROM station s JOIN basin b ON b.id=s.basin_id WHERE b.code='QINGHE' AND s.code='BS'
                """, Long.class);
        mvc.perform(correct(id, """
                {"reason":"补录白沙","changes":[{"lineNo":18,"field":"STATION_RAIN","stationId":%d,"value":1.2}]}
                """.formatted(station))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("READY"));
        mvc.perform(check(id)).andExpect(jsonPath("$.issueCount").value(0));
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM quality_issue WHERE batch_id=? AND resolved_at IS NOT NULL",
                Integer.class, id));
        assertEquals(sent, messages(id));
        mvc.perform(request(id, "corrections", "forecaster", key).content(body.replace("0.743", "0.9")))
                .andExpect(status().isConflict());
    }

    @Test
    void correctSeveralFieldsAndCheckTimeline() throws Exception {
        long id = load("event1.csv");
        mvc.perform(correct(id, """
                {"reason":"复核时间及流量","changes":[
                    {"lineNo":2,"field":"TIME","time":"2023-06-22T06:00:00+08:00"},
                    {"lineNo":3,"field":"Q","value":9.1},{"lineNo":2,"field":"P","value":1.1}]}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("BLOCKED"));
        int sent = messages(id);
        var retry = check(id);
        mvc.perform(retry).andExpect(jsonPath("$.issueCount").value(1));
        mvc.perform(retry).andExpect(status().isOk());
        assertEquals(sent, messages(id));
        mvc.perform(correct(id, """
                {"reason":"修正时间","changes":[{"lineNo":2,"field":"TIME","time":"2023-06-21T16:00:00Z"}]}
                """)).andExpect(jsonPath("$.status").value("READY"));
        assertEquals(9.1, db.queryForObject("SELECT observed_q FROM observation WHERE batch_id=? AND line_no=3",
                Double.class, id));
        assertEquals(1.1, db.queryForObject("SELECT rain_mm FROM observation WHERE batch_id=? AND line_no=2",
                Double.class, id));
    }

    @Test
    void enforcePermissionsAndValidation() throws Exception {
        long id = load("event1.csv");
        for (String action : new String[]{"corrections", "checks"}) {
            for (String role : new String[]{"leader", "admin"}) {
                mvc.perform(request(id, action, role, "blocked")).andExpect(status().isForbidden());
            }
        }
        for (String body : new String[]{
                "{\"changes\":[{\"lineNo\":2,\"field\":\"Q\",\"value\":1}]}",
                "{\"reason\":\"复核\",\"changes\":[{\"lineNo\":2,\"field\":\"EM\",\"value\":-1}]}",
                "{\"reason\":\"复核\",\"changes\":[{\"lineNo\":2,\"field\":\"STATION_RAIN\",\"value\":1}]}"}) {
            mvc.perform(correct(id, body)).andExpect(status().isBadRequest());
        }
        mvc.perform(check(Long.MAX_VALUE)).andExpect(status().isNotFound());
        mvc.perform(correct(id, """
                {"reason":"复核","changes":[{"lineNo":99,"field":"EM","value":1}]}
                """)).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void recomputeWeightedRainAfterStationCorrection() throws Exception {
        long event = db.queryForObject("""
                SELECT e.id FROM flood_event e JOIN basin b ON b.id=e.basin_id
                WHERE b.code='QINGHE' AND e.code='event1'
                """, Long.class);
        String csv = Files.readString(Path.of("../flood-engine/src/test/resources/events/event1.csv"))
                .replace("00:00,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.797", "00:00,,0,0,0,0,0,,0.797");
        var batch = imports.importCsv(event, "rain.csv", csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertEquals("BLOCKED", batch.status());
        long station = db.queryForObject("""
                SELECT s.id FROM station s JOIN flood_event e ON e.basin_id=s.basin_id
                WHERE e.id=? AND s.code='QL'
                """, Long.class, event);
        for (int rain : new int[]{10, 20}) {
            mvc.perform(correct(batch.batchId(), """
                    {"reason":"青岭站复核","changes":[{"lineNo":2,"field":"STATION_RAIN","stationId":%d,"value":%d}]}
                    """.formatted(station, rain))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("DEGRADED")).andExpect(jsonPath("$.blockingCount").value(0));
            assertEquals(0.22 * rain, db.queryForObject("SELECT rain_mm FROM observation WHERE batch_id=? AND line_no=2",
                    Double.class, batch.batchId()), 1e-9);
        }
        mvc.perform(correct(batch.batchId(), """
                {"reason":"采用实测面雨量","changes":[{"lineNo":2,"field":"P","value":4.1}]}
                """)).andExpect(jsonPath("$.status").value("READY"));
        mvc.perform(check(batch.batchId())).andExpect(jsonPath("$.status").value("READY"));
    }

    @Test
    void invalidSecondChangeLeavesFirstUntouched() throws Exception {
        long id = load("event1.csv");
        long station = db.queryForObject("""
                SELECT MIN(station_id) FROM station_rain r JOIN observation o ON o.id=r.obs_id WHERE o.batch_id=?
                """, Long.class, id);
        mvc.perform(correct(id, """
                {"reason":"批量修正","changes":[{"lineNo":2,"field":"STATION_RAIN","stationId":%d,"value":9},
                    {"lineNo":999,"field":"EM","value":1}]}
                """.formatted(station))).andExpect(status().isUnprocessableEntity());
        assertEquals(0.0, db.queryForObject("""
                SELECT r.rain_mm FROM station_rain r JOIN observation o ON o.id=r.obs_id
                WHERE o.batch_id=? AND o.line_no=2 AND r.station_id=?
                """, Double.class, id, station));
    }
}
