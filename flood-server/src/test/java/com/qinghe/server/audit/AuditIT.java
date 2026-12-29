package com.qinghe.server.audit;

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
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
class AuditIT {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired UserMapper users;
    @Autowired JwtUtils jwt;
    @Autowired BatchImportService imports;

    private String token(String name) {
        return "Bearer " + jwt.generate(users.find(name));
    }

    @Test
    void correctionHistory() throws Exception {
        long actor = users.find("forecaster").userId();
        long event = db.queryForObject("SELECT id FROM flood_event WHERE code='event1'", Long.class);
        var file = Path.of("../flood-engine/src/test/resources/events/event1_缺测.csv");
        String key = UUID.randomUUID().toString();
        long id = imports.upload(actor, key, event, "event1.csv", Files.readAllBytes(file)).batch().batchId();
        mvc.perform(post("/api/v1/batches/{id}/corrections", id).header("Authorization", token("forecaster"))
                        .header("Idempotency-Key", UUID.randomUUID()).contentType("application/json")
                        .content("""
                                {"reason":"蒸发皿记录复核","changes":[{"lineNo":30,"field":"EM","value":0.743}]}
                                """))
                .andExpect(status().isOk());

        var query = get("/api/v1/audits").header("Authorization", token("leader"))
                .param("eventId", String.valueOf(event)).param("actorId", String.valueOf(actor))
                .param("objectType", "IMPORT_BATCH").param("objectKey", String.valueOf(id)).param("size", "1");
        mvc.perform(query).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].action").value("BATCH_CORRECT"))
                .andExpect(jsonPath("$.items[0].reason").value("蒸发皿记录复核"))
                .andExpect(jsonPath("$.items[0].detail.fields[0].before").value("-999.0"))
                .andExpect(jsonPath("$.items[0].detail.fields[0].after").value("0.743"))
                .andExpect(jsonPath("$.items[0].rawDetail").doesNotExist());
        mvc.perform(query.param("page", "2")).andExpect(jsonPath("$.items[0].action").value("CSV_IMPORT"))
                .andExpect(content().string(not(containsString(key))));
    }

    @Test
    void systemHistoryAndPermissions() throws Exception {
        String key = UUID.randomUUID().toString();
        db.update("""
                INSERT INTO audit_log(object_type,object_key,action_code,detail,occurred_at)
                VALUES('FORECAST_TASK',?,'MODEL_ATTEMPT',JSON_OBJECT('attempt',2,'success',true,'token','private'),NOW(3))
                """, key);
        mvc.perform(get("/api/v1/audits").header("Authorization", token("admin"))
                        .param("objectType", "FORECAST").param("objectKey", key))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].actorName").value("系统"))
                .andExpect(jsonPath("$.items[0].actorId").doesNotExist())
                .andExpect(jsonPath("$.items[0].detail.attempt").value(2))
                .andExpect(content().string(not(containsString("private"))));
        mvc.perform(get("/api/v1/audits").header("Authorization", token("forecaster")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/audits").header("Authorization", token("leader"))
                        .param("from", "2026-12-29T00:00:00+08:00").param("to", "2026-12-28T00:00:00+08:00"))
                .andExpect(status().isBadRequest());
    }
}
