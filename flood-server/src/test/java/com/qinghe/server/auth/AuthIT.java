package com.qinghe.server.auth;

import com.qinghe.server.annotation.RequireRole;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.mock.web.MockMultipartFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(AuthIT.Probe.class)
class AuthIT {
    @Autowired MockMvc mvc;
    @Autowired Environment env;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;

    // 仅用于检查拦截器是否放行，不执行实际签发。
    @RestController
    static class Probe {
        @RequireRole("LEADER")
        @PostMapping("/api/v1/forecasts/{id}/issue")
        public String issue() { return "ok"; }

        @PostMapping("/api/v1/unmarked")
        public String unmarked() { return "unexpected"; }
    }

    private String login(String username, String role) throws Exception {
        var body = Map.of("username", username, "password", env.getRequiredProperty("qinghe.demo." + username));
        var response = mvc.perform(post("/api/v1/auth/login").contentType("application/json")
                        .content(json.writeValueAsBytes(body)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value(role))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andReturn().getResponse();
        String token = "Bearer " + json.readTree(response.getContentAsByteArray()).get("accessToken").asText();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value(username));
        return token;
    }

    @Test
    void permissionsAreSeparate() throws Exception {
        String forecaster = login("forecaster", "FORECASTER");
        String leader = login("leader", "LEADER");
        String admin = login("admin", "ADMIN");
        for (String token : new String[]{forecaster, leader, admin}) {
            mvc.perform(post("/api/v1/forecasts/1/issue").header("Authorization", token))
                    .andExpect(status().is(token.equals(leader) ? 200 : 403));
            if (!token.equals(forecaster)) {
                mvc.perform(multipart("/api/v1/batches").header("Authorization", token))
                        .andExpect(status().isForbidden());
            }
            mvc.perform(get("/api/v1/users").header("Authorization", token))
                    .andExpect(status().is(token.equals(admin) ? 200 : 403));
        }
        mvc.perform(get("/api/v1/users?role=LEADER&enabled=true").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].role").value("LEADER"))
                .andExpect(jsonPath("$.items[0].passwordHash").doesNotExist());
        mvc.perform(post("/api/v1/unmarked").header("Authorization", admin))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @Transactional
    void uploadAndRetry() throws Exception {
        String token = login("forecaster", "FORECASTER");
        String key = UUID.randomUUID().toString();
        String event = db.queryForObject("""
                SELECT e.id FROM flood_event e JOIN basin b ON b.id=e.basin_id
                WHERE b.code='QINGHE' AND e.code='event1'
                """, String.class);
        byte[] bytes = Files.readAllBytes(Path.of("../flood-engine/src/test/resources/events/event1.csv"));
        var csv = new MockMultipartFile("file", "event1.csv", "text/csv", bytes);
        var broken = new MockMultipartFile("file", "event1.csv", "text/csv", "bad,header".getBytes());
        String url = "/api/v1/batches";
        mvc.perform(multipart(url).file(csv).param("eventId", event)).andExpect(status().isUnauthorized());
        mvc.perform(multipart(url).file(csv).param("eventId", event).header("Authorization", token))
                .andExpect(status().isBadRequest());
        var upload = multipart(url).file(csv).param("eventId", event).header("Authorization", token)
                .header("Idempotency-Key", key);
        var first = mvc.perform(upload).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("READY")).andExpect(jsonPath("$.rowCount").value(40))
                .andReturn().getResponse();
        mvc.perform(upload).andExpect(status().isCreated()).andExpect(content().bytes(first.getContentAsByteArray()));
        mvc.perform(multipart(url).file(broken).param("eventId", event).header("Authorization", token)
                .header("Idempotency-Key", key)).andExpect(status().isConflict());
        mvc.perform(multipart(url).file(broken).param("eventId", event).header("Authorization", token)
                .header("Idempotency-Key", key + "-bad")).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CSV_INVALID")).andExpect(jsonPath("$.batchId").isNumber())
                .andExpect(jsonPath("$.field").value("时间"));
        mvc.perform(multipart(url).file(csv).param("eventId", Long.toString(Long.MAX_VALUE))
                .header("Authorization", token).header("Idempotency-Key", key + "-unknown"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectMissingInvalidAndExpiredCredentials() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/auth/login").contentType("application/json")
                        .content("{\"username\":\"leader\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        var key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(env.getRequiredProperty("qinghe.jwt.secret")));
        String expired = Jwts.builder().issuer("qinghe-flood-server").subject("leader")
                .claim("role", "LEADER").claim("uid", db.queryForObject(
                        "SELECT id FROM sys_user WHERE username='leader'", String.class))
                .expiration(Date.from(Instant.now().minusSeconds(1))).signWith(key).compact();
        for (String token : new String[]{"invalid", expired}) {
            mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    @Transactional
    void revokeOnRoleChangeOrDisable() throws Exception {
        String token = login("leader", "LEADER");
        db.update("UPDATE sys_user SET role_code='FORECASTER' WHERE username='leader'");
        mvc.perform(get("/api/v1/auth/me").header("Authorization", token)).andExpect(status().isUnauthorized());
        db.update("UPDATE sys_user SET role_code='LEADER', enabled=0 WHERE username='leader'");
        mvc.perform(get("/api/v1/auth/me").header("Authorization", token)).andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void queryImportedBatch() throws Exception {
        String forecaster = login("forecaster", "FORECASTER");
        String leader = login("leader", "LEADER");
        String admin = login("admin", "ADMIN");
        String event = db.queryForObject("""
                SELECT e.id FROM flood_event e JOIN basin b ON b.id=e.basin_id
                WHERE b.code='QINGHE' AND e.code='event1'
                """, String.class);
        String name = "event1_缺测.csv";
        var file = new MockMultipartFile("file", name, "text/csv",
                Files.readAllBytes(Path.of("../flood-engine/src/test/resources/events", name)));
        String url = "/api/v1/batches";
        var response = mvc.perform(multipart(url).file(file).param("eventId", event)
                        .header("Authorization", forecaster).header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isCreated()).andReturn().getResponse();
        var batch = json.readTree(response.getContentAsByteArray());
        String id = batch.path("batchId").asText();
        String detail = url + "/" + id;
        String observations = detail + "/observations";
        String issues = "/api/v1/quality-issues";
        for (String path : new String[]{url, detail, observations, issues}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", admin)).andExpect(status().isForbidden());
        }
        mvc.perform(get(url).header("Authorization", leader).param("eventId", event)
                        .param("status", "BLOCKED").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].batchId").value(batch.get("batchId").asInt()));
        mvc.perform(get(detail).header("Authorization", forecaster))
                .andExpect(status().isOk()).andExpect(content().json(batch.toString()));
        mvc.perform(get(observations).header("Authorization", leader).param("size", "1").param("page", "17"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(40))
                .andExpect(jsonPath("$.items[0].lineNo").value(18))
                .andExpect(jsonPath("$.items[0].time").value("2023-06-26T00:00:00+08:00"))
                .andExpect(jsonPath("$.items[0].stationRain.length()").value(6))
                .andExpect(jsonPath("$.items[0].stationRain[4].rainMm").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.items[0].rawRow[5]").value(""));
        mvc.perform(get(observations).header("Authorization", forecaster).param("lineNo", "30")
                        .param("from", "2023-06-28T16:00:00Z").param("to", "2023-06-29T00:00:00+08:00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].emMm").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.items[0].rawRow[8]").value("-999.0"));
        mvc.perform(get(issues).header("Authorization", leader).param("batchId", id)
                        .param("resolved", "false").param("blocking", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].field").value("EM"))
                .andExpect(jsonPath("$.items[0].blocking").value(true))
                .andExpect(jsonPath("$.items[0].resolvedAt").doesNotHaveJsonPath());
        mvc.perform(get(url).header("Authorization", leader).param("size", "101")).andExpect(status().isBadRequest());
        mvc.perform(get(url + "/" + Long.MAX_VALUE).header("Authorization", leader)).andExpect(status().isNotFound());
    }
}
