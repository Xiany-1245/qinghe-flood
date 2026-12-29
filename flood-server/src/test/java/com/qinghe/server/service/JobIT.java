package com.qinghe.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.server.mapper.JobMapper;
import com.qinghe.server.mapper.UserMapper;
import com.qinghe.server.utils.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
class JobIT {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired UserMapper users;
    @Autowired JwtUtils jwt;
    @Autowired JobMapper jobs;
    @Autowired JobScheduler scheduler;
    String admin;
    Map<String, Object> input;

    @BeforeEach
    void prepare() {
        admin = "Bearer " + jwt.generate(users.find("admin"));
        input = new HashMap<>(Map.of("code", "TEST-" + UUID.randomUUID(), "kind", "QC",
                "cronExpr", "0 * * * * *", "zoneId", "Asia/Shanghai", "enabled", true));
    }

    private JsonNode save(Long id, String key, int expected) throws Exception {
        var request = id == null ? post("/api/v1/jobs") : put("/api/v1/jobs/{id}", id);
        var response = mvc.perform(request.header("Authorization", admin).header("Idempotency-Key", key)
                        .contentType("application/json").content(json.writeValueAsBytes(input)))
                .andExpect(status().is(expected)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }

    @Test
    void configureAndStop() throws Exception {
        var created = save(null, "create", 201);
        long id = created.get("jobId").asLong();
        assertEquals(created, save(null, "create", 201));
        mvc.perform(get("/api/v1/jobs").header("Authorization", admin).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].jobId").value(id));

        var original = jobs.find(id);
        var time = Instant.parse("2026-12-28T01:00:00Z");
        scheduler.trigger(original, time);
        scheduler.trigger(original, time);
        input.put("enabled", false);
        save(null, "create", 409);
        assertFalse(save(id, "disable", 200).get("enabled").asBoolean());
        scheduler.trigger(original, time.plusSeconds(60));
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM job_run WHERE job_id=?", Integer.class, id));

        input.put("cronExpr", "0 */5 * * * *");
        input.put("enabled", true);
        assertTrue(save(id, "enable", 200).get("enabled").asBoolean());
        assertEquals("0 */5 * * * *", jobs.find(id).cronExpr());
    }

    @Test
    void validateBindingAndPermissions() throws Exception {
        mvc.perform(get("/api/v1/jobs").header("Authorization", "Bearer " + jwt.generate(users.find("leader"))))
                .andExpect(status().isForbidden());
        input.put("cronExpr", "0 30 7 * *");
        save(null, "invalid-cron", 400);
        input.put("cronExpr", "0 30 7 * * *");
        input.put("zoneId", "not-a-zone");
        save(null, "invalid-zone", 422);
        input.put("zoneId", "Asia/Shanghai");
        input.put("kind", "FORECAST");
        save(null, "missing", 400);
        input.put("eventId", db.queryForObject("SELECT id FROM flood_event WHERE code='event4'", Long.class));
        input.put("schemeId", db.queryForObject("SELECT id FROM scheme WHERE status='TRIAL' LIMIT 1", Long.class));
        save(null, "trial", 409);
        input.put("schemeId", db.queryForObject("SELECT id FROM scheme WHERE default_slot=1", Long.class));
        save(null, "valid", 201);
        input.put("kind", "HEALTH");
        save(null, "extra", 400);
    }

    @Autowired JobWorker worker;
    @Autowired JobRunService runs;
    @Autowired BatchImportService imports;
    @Autowired ForecastWorker forecasts;

    private long create(String kind) throws Exception {
        input.put("code", "TEST-" + UUID.randomUUID());
        input.put("kind", kind);
        if (!kind.equals("FORECAST")) {
            input.remove("eventId");
            input.remove("schemeId");
        }
        return save(null, UUID.randomUUID().toString(), 201).get("jobId").asLong();
    }

    private long start(long job, String key) throws Exception {
        var result = mvc.perform(post("/api/v1/jobs/{id}/runs", job).header("Authorization", admin)
                        .header("Idempotency-Key", key))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("WAITING"))
                .andReturn().getResponse();
        long id = json.readTree(result.getContentAsByteArray()).get("runId").asLong();
        assertEquals("/api/v1/job-runs/" + id, result.getHeader("Location"));
        return id;
    }

    @Test
    void manualExecutionAndHistory() throws Exception {
        input.put("enabled", false);
        long job = create("HEALTH");
        long id = start(job, "run-1");
        assertEquals(id, start(job, "run-1"));
        worker.execute(id);
        worker.execute(id);
        mvc.perform(get("/api/v1/job-runs/{id}", id).header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.elapsedMs").isNumber());
        mvc.perform(get("/api/v1/job-runs").header("Authorization", admin).param("jobId", String.valueOf(job)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].runId").value(id));
        mvc.perform(get("/api/v1/job-runs").header("Authorization", "Bearer " + jwt.generate(users.find("leader"))))
                .andExpect(status().isForbidden());
        long report = start(create("REPORT"), "report");
        worker.execute(report);
        assertEquals("SUCCESS", runs.detail(report).status());
        assertEquals("UP", db.queryForObject("SELECT metrics->>'$.services.model' FROM daily_report WHERE run_id=?",
                String.class, report));
    }

    @Test
    void forecastAndRemind() throws Exception {
        long event = db.queryForObject("SELECT id FROM flood_event WHERE code='event1'", Long.class);
        var path = java.nio.file.Path.of("../flood-engine/src/test/resources/events");
        imports.importCsv(event, "event1.csv", java.nio.file.Files.readAllBytes(path.resolve("event1.csv")));
        input.put("eventId", event);
        input.put("schemeId", db.queryForObject("SELECT id FROM scheme WHERE default_slot=1", Long.class));
        long job = create("FORECAST");
        long run = start(job, "forecast");
        worker.execute(run);
        var result = runs.detail(run);
        assertEquals("SUCCESS", result.status(), result.error());
        assertNotNull(result.taskId());
        long task = result.taskId();
        forecasts.run(task);
        assertEquals("READY", db.queryForObject("SELECT status FROM forecast_task WHERE id=?", String.class, task));
        db.update("UPDATE forecast_task SET status='REVIEW' WHERE id=?", task);
        long reminder = start(create("REMIND"), "remind");
        worker.execute(reminder);
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM inbox WHERE event_key=? AND user_id=?",
                Integer.class, "REMINDER:" + reminder + ":" + task, users.find("leader").userId()));

        // 最新批次被阻断时，不回退到旧批次。
        imports.importCsv(event, "missing.csv", java.nio.file.Files.readAllBytes(path.resolve("event1_缺测.csv")));
        long qc = start(create("QC"), "inspect");
        worker.execute(qc);
        assertEquals("SUCCESS", runs.detail(qc).status());
        long failed = start(job, "blocked");
        worker.execute(failed);
        assertEquals("FAILED", runs.detail(failed).status());
        assertNull(runs.detail(failed).taskId());
        assertTrue(runs.detail(failed).error().contains("最新批次"));
    }
}
