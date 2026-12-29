package com.qinghe.server.monitor;

import com.qinghe.pojo.vo.SimulationResult;
import com.qinghe.server.client.ModelClient;
import com.qinghe.server.mapper.UserMapper;
import com.qinghe.server.service.BatchImportService;
import com.qinghe.server.service.MonitorService;
import com.qinghe.server.utils.JwtUtils;
import org.apache.commons.csv.CSVFormat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
class MonitorIT {
    @Autowired MockMvc mvc;
    @Autowired JwtUtils jwt;
    @Autowired UserMapper users;
    @Autowired JdbcTemplate db;
    @Autowired BatchImportService imports;
    @Autowired MonitorService monitor;
    @MockitoBean ModelClient model;
    String auth;

    @BeforeEach
    void prepare() {
        auth = "Bearer " + jwt.generate(users.find("admin"));
        when(model.health()).thenReturn(new SimulationResult.Health("UP", OffsetDateTime.now()));
    }

    @Test
    void outageAndRecovery() throws Exception {
        when(model.health()).thenThrow(new RestClientException("offline"))
                .thenThrow(new RestClientException("offline"))
                .thenReturn(new SimulationResult.Health("UP", OffsetDateTime.now()));
        mvc.perform(get("/health")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.services").doesNotExist());
        mvc.perform(get("/api/v1/monitor").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.services.model").value("DOWN"))
                .andExpect(jsonPath("$.services.mysql").value("UP"));
        mvc.perform(get("/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.checkedAt").exists());
        mvc.perform(get("/api/v1/monitor").header("Authorization", "Bearer " + jwt.generate(users.find("leader"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/monitor").header("Authorization", auth)
                        .param("from", "2026-01-02T00:00:00Z").param("to", "2026-01-01T00:00:00Z"))
                .andExpect(status().isBadRequest());
    }

    private long run(String kind, String state, String endedAt) {
        db.update("INSERT INTO job_def(code,kind,cron_expr,zone_id,enabled) VALUES(?,?,'0 * * * * *','Asia/Shanghai',0)",
                UUID.randomUUID().toString(), kind);
        db.update("""
                INSERT INTO job_run(job_id,trigger_key,planned_at,ended_at,status,details)
                VALUES(LAST_INSERT_ID(),'test',?,?,?,JSON_OBJECT('kind',?))
                """, endedAt, endedAt, state, kind);
        return db.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Test
    void historicalAvailability() throws Exception {
        run("HEALTH", "SUCCESS", "2020-01-01 00:00:00");
        run("HEALTH", "FAILED", "2020-01-01 00:01:00");
        run("HEALTH", "SUCCESS", "2020-01-01 00:02:00");
        mvc.perform(get("/api/v1/monitor").header("Authorization", auth)
                        .param("from", "2020-01-01T00:00:30+08:00").param("to", "2020-01-01T00:04:30+08:00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statistics.observedSeconds").value(240))
                .andExpect(jsonPath("$.statistics.downtimeSeconds").value(60))
                .andExpect(jsonPath("$.statistics.availability").value(0.75))
                .andExpect(jsonPath("$.statistics.arrivalRate").doesNotExist());
    }

    @Test
    void reportSnapshots() throws Exception {
        long event = db.queryForObject("SELECT id FROM flood_event WHERE code='event4'", Long.class);
        var path = Path.of("../flood-engine/src/test/resources/events/event4.csv");
        long batch = imports.importCsv(event, "event4.csv", Files.readAllBytes(path)).batchId();
        String date = LocalDate.now(MonitorService.ZONE).toString();
        long first = run("REPORT", "SUCCESS", date + " 00:00:00");
        monitor.generate(first, monitor.services());
        db.update("""
                UPDATE station_rain r JOIN observation o ON o.id=r.obs_id
                SET r.rain_mm=NULL WHERE o.batch_id=? AND o.line_no BETWEEN 2 AND 5
                """, batch);
        long second = run("REPORT", "SUCCESS", date + " 00:00:00");
        monitor.generate(second, monitor.services());
        mvc.perform(get("/api/v1/daily-reports").header("Authorization", auth).param("date", date))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].runId").value(second))
                .andExpect(jsonPath("$.items[0].statistics.received").value(216))
                .andExpect(jsonPath("$.items[0].statistics.arrivalRate").value(0.9))
                .andExpect(jsonPath("$.items[1].statistics.received").value(240));
        assertEquals(1.0, arrival(first));
        assertEquals(0.9, arrival(second));
        mvc.perform(get("/api/v1/daily-reports/{id}/export", Long.MAX_VALUE).header("Authorization", auth))
                .andExpect(status().isNotFound());
    }

    private double arrival(long id) throws Exception {
        var response = mvc.perform(get("/api/v1/daily-reports/{id}/export", id).header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn().getResponse();
        var format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
        try (var csv = format.parse(new StringReader(response.getContentAsString()))) {
            var row = csv.getRecords().get(0);
            assertEquals(String.valueOf(id), row.get("runId"));
            return Double.parseDouble(row.get("arrivalRate"));
        }
    }
}
