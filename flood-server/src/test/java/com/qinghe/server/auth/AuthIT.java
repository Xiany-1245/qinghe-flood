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

    // 仅用于检查拦截器是否放行，不执行实际签发或导入。
    @RestController
    static class Probe {
        @RequireRole("LEADER")
        @PostMapping("/api/v1/forecasts/{id}/issue")
        public String issue() { return "ok"; }

        @RequireRole("FORECASTER")
        @PostMapping("/api/v1/batches")
        public String upload() { return "ok"; }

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
            mvc.perform(post("/api/v1/batches").header("Authorization", token))
                    .andExpect(status().is(token.equals(forecaster) ? 200 : 403));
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
}
