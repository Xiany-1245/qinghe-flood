package com.qinghe.server.forecast;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.vo.SimulationResult;
import com.qinghe.server.mapper.ForecastMapper;
import com.qinghe.server.mapper.UserMapper;
import com.qinghe.server.service.*;
import com.qinghe.server.utils.JwtUtils;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
class ForecastIT {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired JwtUtils jwt;
    @Autowired UserMapper users;
    @Autowired ForecastMapper mapper;
    @Autowired BatchImportService imports;
    @Autowired ForecastWorker worker;
    @Autowired ForecastResultService results;
    String token;
    long batch;
    long scheme;

    @BeforeEach
    void prepare() throws Exception {
        token = "Bearer " + jwt.generate(users.find("forecaster"));
        long event = db.queryForObject("SELECT id FROM flood_event WHERE code='event4'", Long.class);
        scheme = db.queryForObject("SELECT id FROM scheme WHERE default_slot=1", Long.class);
        var file = Path.of("../flood-engine/src/test/resources/events/event4.csv");
        batch = imports.importCsv(event, "event4.csv", Files.readAllBytes(file)).batchId();
    }

    private long submit(String key, String date, int expected) throws Exception {
        var body = Map.of("batchId", batch, "schemeId", scheme, "forecastAt", date);
        var response = mvc.perform(post("/api/v1/forecasts").header("Authorization", token)
                        .header("Idempotency-Key", key).contentType("application/json")
                        .content(json.writeValueAsBytes(body)))
                .andExpect(status().is(expected)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).path("taskId").asLong();
    }

    @Test
    void event4() throws Exception {
        String key = UUID.randomUUID().toString();
        String date = "2023-08-27T00:00:00+08:00";
        long id = submit(key, date, 202);
        assertEquals(id, submit(key, date, 202));
        submit(key, "2023-08-27T06:00:00+08:00", 409);
        assertFalse(mapper.snapshot(id).input().contains("observedQ"));
        worker.run(id);
        worker.run(id);
        var response = mvc.perform(get("/api/v1/forecasts/" + id).header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse();
        var detail = json.readTree(response.getContentAsByteArray());
        assertEquals("READY", detail.path("status").asText(), detail.toString());
        assertEquals("NORMAL", detail.path("severity").asText());
        assertEquals(407.0080512723139, detail.path("peakQ").asDouble(), 1e-9);
        assertEquals("2023-08-30T00:00:00+08:00", detail.path("peakAt").asText());
        assertEquals(0.9984638170062344, detail.at("/metrics/dc").asDouble(), 1e-9);
        assertEquals(4.461570607106591, detail.at("/metrics/rmse").asDouble(), 1e-9);
        var rows = exportErrors(id);
        assertEquals(40, rows.size());
        var first = rows.get(0);
        assertEquals(date, first.get("time"));
        assertEquals(Double.parseDouble(first.get("simulatedQ")) - Double.parseDouble(first.get("observedQ")),
                Double.parseDouble(first.get("errorQ")), 1e-10);
        assertEquals(0.9984638170062344, Double.parseDouble(first.get("dc")), 1e-9);
        assertEquals(4.461570607106591, Double.parseDouble(first.get("rmse")), 1e-9);
        assertTrue(first.get("unavailableReason").isEmpty());
        var baseline = Files.readAllLines(Path.of("../results/event4_validation.csv"));
        var points = detail.path("points");
        assertEquals(40, points.size());
        for (int i = 0; i < points.size(); i++) {
            double expected = Double.parseDouble(baseline.get(i + 1).split(",")[2]);
            assertEquals(expected, points.get(i).path("simulatedQ").asDouble(), 1e-9);
        }
    }

    @Test
    void failedAttempts() throws Exception {
        long id = submit(UUID.randomUUID().toString(), "2023-08-27T00:00:00+08:00", 202);
        var offline = mock(ModelService.class);
        when(offline.simulate(anyString(), any())).thenThrow(new RestClientException("服务不可用"));
        new ForecastWorker(mapper, offline, results, json).run(id);
        verify(offline, times(3)).simulate(anyString(), any());
        assertEquals("FAILED", mapper.detail(id).getStatus());
        assertTrue(mapper.points(id).isEmpty());
        assertEquals(3, db.queryForObject("SELECT COUNT(*) FROM audit_log WHERE task_id=? AND action_code='MODEL_ATTEMPT'",
                Integer.class, id));
        assertTrue(db.queryForObject("SELECT COUNT(*) FROM inbox WHERE event_key=?", Integer.class, "FAILED:" + id) >= 2);
    }

    private JsonNode review(long id, String action, String auth, String key, String reason, int expected)
            throws Exception {
        var request = post("/api/v1/forecasts/{id}/{action}", id, action)
                .header("Authorization", auth).header("Idempotency-Key", key);
        if (reason != null) {
            request.contentType("application/json").content(json.writeValueAsBytes(Map.of("reason", reason)));
        }
        var response = mvc.perform(request).andExpect(status().is(expected)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }

    @Test
    void issueOnce() throws Exception {
        long id = submit(UUID.randomUUID().toString(), "2023-08-27T00:00:00+08:00", 202);
        worker.run(id);
        var leader = users.find("leader");
        String auth = "Bearer " + jwt.generate(leader);
        review(id, "issue", auth, "early", null, 409);
        var receipt = review(id, "submit", token, "submit-1", null, 200);
        assertEquals("REVIEW", receipt.path("status").asText());
        review(id, "issue", token, "forbidden", null, 403);
        review(id, "issue", "Bearer " + jwt.generate(users.find("admin")), "admin", null, 403);

        var product = review(id, "issue", auth, "issue-1", null, 201);
        assertEquals(leader.displayName(), product.path("signerName").asText());
        assertEquals("event4", product.path("eventCode").asText());
        assertEquals(40, product.path("points").size());
        assertEquals(product.path("productNo").asText(), mapper.detail(id).getProductNo());
        assertEquals(product, review(id, "issue", auth, "issue-1", null, 201));
        checkProduct(product, auth);
        assertEquals(receipt, review(id, "submit", token, "submit-1", null, 200));
        review(id, "issue", auth, "issue-2", null, 409);
        review(id, "reject", auth, "late", "已签发", 409);
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM product WHERE task_id=?", Integer.class, id));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM inbox WHERE user_id=? AND event_key=?",
                Integer.class, users.find("forecaster").userId(), "ISSUED:" + id));
    }

    // 用同一份签发结果核对历史查询和起报快照。
    private void checkProduct(JsonNode product, String leader) throws Exception {
        String number = product.get("productNo").asText();
        String path = "/api/v1/products/" + number;
        long id = product.get("taskId").asLong();
        String eventId = String.valueOf(mapper.detail(id).getEventId());
        String signedAt = product.get("signedAt").asText();

        mvc.perform(get("/api/v1/products").header("Authorization", token)
                        .param("eventId", eventId).param("from", signedAt).param("to", signedAt).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].productNo").value(number))
                .andExpect(jsonPath("$.items[0].status").value("ISSUED"));
        mvc.perform(get("/api/v1/products").header("Authorization", token)
                        .param("from", "2026-01-02T00:00:00+08:00").param("to", "2026-01-01T00:00:00+08:00"))
                .andExpect(status().isBadRequest());

        var response = mvc.perform(get(path).header("Authorization", leader))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertEquals(product, json.readTree(response.getContentAsByteArray()));
        mvc.perform(get(path + "/trace").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.batch.batchId").value(batch))
                .andExpect(jsonPath("$.scheme.schemeId").value(scheme))
                .andExpect(jsonPath("$.modelInput.observations.length()").value(40))
                .andExpect(jsonPath("$.event.initialState.WU").isNumber())
                .andExpect(jsonPath("$.metrics.dc").isNumber())
                .andExpect(jsonPath("$.revisions").isEmpty());
        mvc.perform(get(path + "-missing").header("Authorization", token)).andExpect(status().isNotFound());
        mvc.perform(get(path + "/trace").header("Authorization", "Bearer " + jwt.generate(users.find("admin"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectAndRestart() throws Exception {
        String date = "2023-08-27T00:00:00+08:00";
        long id = submit(UUID.randomUUID().toString(), date, 202);
        worker.run(id);
        String auth = "Bearer " + jwt.generate(users.find("leader"));
        review(id, "submit", token, "submit-2", null, 200);
        review(id, "reject", auth, "reject-1", "  ", 400);
        review(id, "reject", auth, "reject-1", "核对雨量", 200);
        review(id, "reject", auth, "reject-1", "不同原因", 409);
        review(id, "submit", token, "submit-3", null, 409);
        review(id, "issue", auth, "after-reject", null, 409);

        var body = Map.of("batchId", batch, "schemeId", scheme, "forecastAt", date,
                "sourceId", id, "changeReason", "已复核雨量");
        var response = mvc.perform(post("/api/v1/forecasts").header("Authorization", token)
                        .header("Idempotency-Key", UUID.randomUUID()).contentType("application/json")
                        .content(json.writeValueAsBytes(body)))
                .andExpect(status().isAccepted()).andReturn().getResponse();
        long next = json.readTree(response.getContentAsByteArray()).get("taskId").asLong();
        assertNotEquals(id, next);
        assertEquals(id, mapper.detail(next).getSourceId());
        assertEquals("REJECTED", mapper.detail(id).getStatus());
        assertEquals("核对雨量", mapper.detail(id).getRejectionReason());
    }

    private JsonNode experiment(long id, String action, String key, Long target, int statusCode) throws Exception {
        var request = post("/api/v1/forecasts/{id}/{action}", id, action)
                .header("Authorization", token).header("Idempotency-Key", key);
        if (target != null) {
            request.contentType("application/json").content(json.writeValueAsBytes(Map.of("targetSchemeId", target)));
        }
        var response = mvc.perform(request).andExpect(status().is(statusCode)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }

    @Test
    void replayOriginalSnapshot() throws Exception {
        String key = UUID.randomUUID().toString();
        long original = submit(key, "2023-08-27T00:00:00+08:00", 202);
        worker.run(original);
        var snapshot = mapper.snapshot(original);
        var points = mapper.points(original);

        // 修改当前雨量后，重算仍应使用原快照。
        db.update("UPDATE observation SET rain_mm=rain_mm+5 WHERE batch_id=?", batch);
        var receipt = experiment(original, "replay", key, null, 202);
        long id = receipt.get("taskId").asLong();
        assertNotEquals(original, id);
        assertEquals("REPLAY", receipt.get("kind").asText());
        assertEquals(receipt, experiment(original, "replay", key, null, 202));
        assertEquals(snapshot, mapper.snapshot(id));
        worker.run(id);
        assertEquals(points, mapper.points(id));
        assertEquals(points, mapper.points(original));
        assertNull(mapper.detail(id).getSeverity());
        mvc.perform(get("/api/v1/forecasts/{id}/differences", id).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.differenceCount").value(0))
                .andExpect(jsonPath("$.points.length()").value(40));
        review(id, "submit", token, key, null, 409);
        var denied = experiment(original, "compare", key, scheme, 422);
        assertEquals("VALIDATION_EVENT_LOCKED", denied.get("code").asText());
    }

    @Test
    void compareCalibrationParameters() throws Exception {
        long event = db.queryForObject("SELECT id FROM flood_event WHERE code='event1'", Long.class);
        var file = Path.of("../flood-engine/src/test/resources/events/event1.csv");
        batch = imports.importCsv(event, "event1.csv", Files.readAllBytes(file)).batchId();
        String key = UUID.randomUUID().toString();
        long original = submit(key, "2023-06-22T00:00:00+08:00", 202);
        worker.run(original);
        long target = db.queryForObject("SELECT id FROM scheme WHERE code='QH-INITIAL' AND status='TRIAL' LIMIT 1",
                Long.class);
        experiment(original, "compare", key, scheme, 409);
        var receipt = experiment(original, "compare", key, target, 202);
        long id = receipt.get("taskId").asLong();
        assertEquals("COMPARE", receipt.get("kind").asText());
        var before = json.readTree(mapper.snapshot(original).input());
        var after = json.readTree(mapper.snapshot(id).input());
        assertEquals(before.get("observations"), after.get("observations"));
        assertEquals(before.get("initialState"), after.get("initialState"));
        assertNotEquals(before.get("parameters"), after.get("parameters"));
        worker.run(id);
        mvc.perform(get("/api/v1/forecasts/{id}/differences", id).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.differenceCount").value(org.hamcrest.Matchers.greaterThan(0)));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM warning WHERE task_id=?", Integer.class, id));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM inbox WHERE event_key IN (?,?)",
                Integer.class, "WARNING:" + id, "FAILED:" + id));
    }

    private List<CSVRecord> exportErrors(long id) throws Exception {
        var response = mvc.perform(get("/api/v1/forecasts/{id}/errors.csv", id).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=errors-" + id + ".csv"))
                .andReturn().getResponse();
        var format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
        try (var csv = format.parse(new StringReader(response.getContentAsString()))) {
            return csv.getRecords();
        }
    }

    @Test
    void exportWithMissingObservation() throws Exception {
        db.update("UPDATE observation SET observed_q=NULL WHERE batch_id=? ORDER BY line_no LIMIT 1", batch);
        long id = submit(UUID.randomUUID().toString(), "2023-08-27T00:00:00+08:00", 202);
        String path = "/api/v1/forecasts/" + id + "/errors.csv";
        mvc.perform(get(path).header("Authorization", token)).andExpect(status().isConflict());
        mvc.perform(get(path).header("Authorization", "Bearer " + jwt.generate(users.find("leader"))))
                .andExpect(status().isForbidden());
        worker.run(id);
        var rows = exportErrors(id);
        assertFalse(rows.get(0).get("simulatedQ").isEmpty());
        assertTrue(rows.get(0).get("observedQ").isEmpty());
        assertTrue(rows.get(0).get("errorQ").isEmpty());
        assertFalse(rows.get(1).get("errorQ").isEmpty());
        for (var row : rows) {
            assertTrue(row.get("dc").isEmpty() && row.get("rmse").isEmpty());
            assertTrue(row.get("peakErrorQ").isEmpty() && row.get("peakErrorHours").isEmpty());
            assertFalse(row.get("unavailableReason").isEmpty());
        }
    }

    // 注入四个边界洪峰，沿用实际结果入库和预警流程。
    private long warningTask(double peak) throws Exception {
        String date = "2023-08-27T00:00:00+08:00";
        long id = submit(UUID.randomUUID().toString(), date, 202);
        mapper.claim(id);
        var point = new SimulationResult.Point(OffsetDateTime.parse(date), peak);
        results.save(id, mapper.snapshot(id), List.of(point), List.of(400.0));
        return id;
    }

    private JsonNode handleWarning(long id, String auth, String key, String opinion, int expected) throws Exception {
        var response = mvc.perform(post("/api/v1/warnings/{id}/handle", id).header("Authorization", auth)
                        .header("Idempotency-Key", key).contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("opinion", opinion))))
                .andExpect(status().is(expected)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }

    @Test
    void warningLevelsAndHandling() throws Exception {
        long normal = warningTask(499.99);
        assertEquals("NORMAL", mapper.detail(normal).getSeverity());
        assertEquals("ALERT", mapper.detail(warningTask(500)).getSeverity());
        assertEquals("ALERT", mapper.detail(warningTask(899.99)).getSeverity());
        long id = warningTask(900);
        assertEquals("GUARANTEE", mapper.detail(id).getSeverity());

        String leader = "Bearer " + jwt.generate(users.find("leader"));
        String admin = "Bearer " + jwt.generate(users.find("admin"));
        String key = UUID.randomUUID().toString();
        mvc.perform(get("/api/v1/warnings").header("Authorization", token)
                        .param("severity", "GUARANTEE").param("handled", "false").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].taskId").value(id))
                .andExpect(jsonPath("$.items[0].handledAt").doesNotExist());
        handleWarning(normal, token, key, "确认", 404);
        handleWarning(id, admin, key, "确认", 403);
        handleWarning(id, leader, key, "  ", 400);
        var saved = handleWarning(id, leader, key, "已核对洪峰", 200);
        assertEquals(500, saved.at("/thresholds/warnQ").asDouble());
        assertEquals(900, saved.at("/thresholds/guaranteeQ").asDouble());
        assertTrue(saved.hasNonNull("handledAt"));
        assertEquals(saved, handleWarning(id, leader, key, "已核对洪峰", 200));
        handleWarning(id, leader, key, "更改意见", 409);
        handleWarning(id, token, "second", "重复处理", 409);
        mvc.perform(get("/api/v1/warnings").header("Authorization", leader).param("handled", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].opinion").value("已核对洪峰"));
        assertEquals("READY", mapper.detail(id).getStatus());
        assertEquals(1, db.queryForObject("""
                SELECT COUNT(*) FROM audit_log WHERE task_id=? AND actor_id=? AND action_code='WARNING_HANDLE'
                """, Integer.class, id, users.find("leader").userId()));
    }
}
