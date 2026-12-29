package com.qinghe.server.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.dto.ForecastRequest;
import com.qinghe.server.mapper.ForecastMapper;
import com.qinghe.server.mapper.UserMapper;
import com.qinghe.server.service.BatchImportService;
import com.qinghe.server.service.ForecastService;
import com.qinghe.server.utils.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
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
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
class AdminIT {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserMapper users;
    @Autowired JwtUtils jwt;
    @Autowired JdbcTemplate db;
    @Autowired ForecastMapper forecasts;
    @Autowired ForecastService service;
    @Autowired BatchImportService imports;
    String admin;
    String forecaster;

    @BeforeEach
    void login() {
        admin = "Bearer " + jwt.generate(users.find("admin"));
        forecaster = "Bearer " + jwt.generate(users.find("forecaster"));
    }

    private JsonNode write(MockHttpServletRequestBuilder request, String key, Object body, int expected) throws Exception {
        var response = mvc.perform(request.header("Authorization", admin).header("Idempotency-Key", key)
                        .contentType("application/json").content(json.writeValueAsBytes(body)))
                .andExpect(status().is(expected)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }

    private String login(String name, String password, int expected) throws Exception {
        var response = mvc.perform(post("/api/v1/auth/login").contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("username", name, "password", password))))
                .andExpect(status().is(expected)).andReturn().getResponse();
        return "Bearer " + json.readTree(response.getContentAsByteArray()).path("accessToken").asText();
    }

    @Test
    void accountLifecycle() throws Exception {
        String name = "test-" + UUID.randomUUID();
        String password = UUID.randomUUID().toString();
        var body = Map.of("username", name, "password", password, "displayName", "测试员", "role", "FORECASTER");
        var created = write(post("/api/v1/users"), "create", body, 201);
        assertEquals(created, write(post("/api/v1/users"), "create", body, 201));
        assertFalse(created.has("password") || created.has("authVersion"));
        write(post("/api/v1/users"), "create", Map.of("username", name, "password", "other",
                "displayName", "测试员", "role", "FORECASTER"), 409);
        String path = "/api/v1/users/" + created.get("userId").asLong();
        String old = login(name, password, 200);
        String replacement = UUID.randomUUID().toString();
        var reset = Map.of("displayName", "新姓名", "role", "FORECASTER", "enabled", true, "password", replacement);
        write(put(path), "reset", reset, 200);
        mvc.perform(get("/api/v1/auth/me").header("Authorization", old)).andExpect(status().isUnauthorized());
        login(name, password, 401);
        login(name, replacement, 200);
        write(put(path), "disable", Map.of("displayName", "新姓名", "role", "LEADER", "enabled", false), 200);
        login(name, replacement, 401);
        write(put(path), "enable", Map.of("displayName", "新姓名", "role", "LEADER", "enabled", true), 200);
        String current = login(name, replacement, 200);
        mvc.perform(get("/api/v1/auth/me").header("Authorization", current))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("LEADER"));
        for (String detail : db.queryForList("SELECT detail FROM audit_log WHERE object_type='USER'", String.class)) {
            assertFalse(detail.contains(password) || detail.contains(replacement) || detail.contains("$2a$"));
        }
    }

    @Test
    void thresholdsOnlyAffectNewTasks() throws Exception {
        long basin = db.queryForObject("SELECT id FROM basin WHERE code='QINGHE'", Long.class);
        mvc.perform(get("/api/v1/basins").header("Authorization", forecaster))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].stations.length()").value(7));
        mvc.perform(get("/api/v1/events").param("basinId", String.valueOf(basin)).param("purpose", "VALIDATION")
                        .header("Authorization", forecaster))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].code").value("event4"))
                .andExpect(jsonPath("$.items[0].initialState.WU").isNumber());

        long event = db.queryForObject("SELECT id FROM flood_event WHERE code='event4'", Long.class);
        long scheme = db.queryForObject("SELECT id FROM scheme WHERE default_slot=1", Long.class);
        var csv = Path.of("../flood-engine/src/test/resources/events/event4.csv");
        long batch = imports.importCsv(event, "event4.csv", Files.readAllBytes(csv)).batchId();
        var request = new ForecastRequest(batch, scheme, OffsetDateTime.now(), null, null, null);
        long actor = users.find("forecaster").userId();
        long first = service.submit(actor, "first", request).taskId();
        var before = forecasts.snapshot(first);

        String path = "/api/v1/basins/" + basin + "/thresholds";
        var valid = Map.of("warnQ", 420.5, "guaranteeQ", 820.5);
        mvc.perform(put(path).header("Authorization", forecaster).header("Idempotency-Key", "forbidden")
                        .contentType("application/json").content(json.writeValueAsBytes(valid)))
                .andExpect(status().isForbidden());
        write(put(path), "bad", Map.of("warnQ", 500, "guaranteeQ", 500), 400);
        var result = write(put(path), "change", valid, 200);
        assertEquals(result, write(put(path), "change", valid, 200));
        assertEquals(before, forecasts.snapshot(first));
        long second = service.submit(actor, "second", request).taskId();
        assertEquals(420.5, forecasts.snapshot(second).warnQ());
        assertEquals(820.5, forecasts.snapshot(second).guaranteeQ());
        mvc.perform(get("/api/v1/audits").param("objectType", "BASIN").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].detail.fields[0].name").value("warnQ"));
    }
}
