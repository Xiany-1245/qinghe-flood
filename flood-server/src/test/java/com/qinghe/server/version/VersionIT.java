package com.qinghe.server.version;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.server.mapper.UserMapper;
import com.qinghe.server.mapper.VersionMapper;
import com.qinghe.server.utils.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Transactional
class VersionIT {
    @Autowired MockMvc mvc;
    @Autowired JwtUtils jwt;
    @Autowired UserMapper users;
    @Autowired VersionMapper versions;
    @Autowired ObjectMapper json;
    String admin;
    String forecaster;

    @BeforeEach
    void login() {
        admin = "Bearer " + jwt.generate(users.find("admin"));
        forecaster = "Bearer " + jwt.generate(users.find("forecaster"));
    }

    private JsonNode write(String path, Object data, int status) throws Exception {
        var result = mvc.perform(post("/api/v1/" + path).header("Authorization", admin)
                        .header("Idempotency-Key", UUID.randomUUID()).contentType("application/json")
                        .content(json.writeValueAsBytes(data)))
                .andExpect(status().is(status)).andReturn();
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    @Test
    void parameters() throws Exception {
        mvc.perform(get("/api/v1/models").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").isNumber());
        mvc.perform(get("/api/v1/models").header("Authorization", forecaster)).andExpect(status().isForbidden());
        write("models", Map.of("versionCode", "unknown", "artifactRef", "unknown"), 404);
        var base = versions.parameterByCode("V1.0");
        assertEquals(16, base.getValues().size());
        String path = "/api/v1/parameters/" + base.getParamId();
        var csv = mvc.perform(get(path + "/export").header("Authorization", forecaster))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        var file = new MockMultipartFile("file", "params.csv", "text/csv", csv);
        String key = UUID.randomUUID().toString();
        var request = multipart("/api/v1/parameters/import").file(file).param("versionCode", "test-import")
                .param("reason", "导入验证").header("Authorization", admin).header("Idempotency-Key", key);
        var imported = mvc.perform(request).andExpect(status().isCreated()).andReturn();
        mvc.perform(request).andExpect(status().isCreated())
                .andExpect(content().json(imported.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)));
        mvc.perform(multipart("/api/v1/parameters/import").file(file).param("versionCode", "test-other")
                .param("reason", "不同请求").header("Authorization", admin).header("Idempotency-Key", key))
                .andExpect(status().isConflict());
        base.getValues().put("K", 0.8);
        var changed = write("parameters", Map.of("versionCode", "test-edit", "reason", "调整蒸发系数",
                "baseParamId", base.getParamId(), "values", base.getValues()), 201);
        mvc.perform(get("/api/v1/parameters/" + changed.get("paramId") + "/diff")
                        .param("baseParamId", Long.toString(base.getParamId())).header("Authorization", forecaster))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("K"))
                .andExpect(jsonPath("$[0].before").value(0.7)).andExpect(jsonPath("$[0].after").value(0.8));
        base.getValues().put("K", -1.0);
        write("parameters", Map.of("versionCode", "test-invalid", "reason", "无效参数", "values", base.getValues()), 422);
    }

    @Test
    void switchAndRollback() throws Exception {
        long model = versions.modelByCode("xaj-a64808c").modelId();
        long param = versions.parameterByCode("V1.0").getParamId();
        var input = Map.of("name", "测试方案", "code", "QH-TEST", "sourceRef", "QH-CSV", "modelId", model, "paramId", param);
        long id = write("schemes", input, 201).get("schemeId").asLong();
        String first = "schemes/" + id;
        mvc.perform(get("/api/v1/" + first).header("Authorization", forecaster)).andExpect(status().isNotFound());
        assertEquals("ACTIVE", transition(id, "ACTIVATE", 200).path("status").asText());
        var edit = new java.util.HashMap<String, Object>(input);
        edit.put("reason", "更改名称");
        edit.put("name", "第二版");
        long next = write(first + "/revisions", edit, 201).get("schemeId").asLong();
        transition(next, "TRIAL", 200);
        transition(next, "ACTIVATE", 200);
        assertTrue(transition(next, "SET_DEFAULT", 200).path("isDefault").asBoolean());
        assertTrue(transition(id, "ROLLBACK", 200).path("isDefault").asBoolean());
        mvc.perform(get("/api/v1/schemes").header("Authorization", forecaster).param("code", "QH-TEST"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        edit.put("paramId", versions.parameterByCode("V0.1").getParamId());
        long trial = write(first + "/revisions", edit, 201).get("schemeId").asLong();
        assertEquals("REGRESSION_REQUIRED", transition(trial, "ACTIVATE", 409).path("code").asText());
        mvc.perform(delete("/api/v1/schemes/" + trial).header("Authorization", admin)
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/" + first).header("Authorization", admin)
                .header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isConflict());
    }

    private JsonNode transition(long id, String action, int status) throws Exception {
        return write("schemes/" + id + "/transitions", Map.of("action", action, "reason", "联调验证"), status);
    }
}
