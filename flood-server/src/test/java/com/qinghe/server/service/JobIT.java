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
}
