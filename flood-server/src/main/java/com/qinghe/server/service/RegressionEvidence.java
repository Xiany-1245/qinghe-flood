package com.qinghe.server.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.vo.SchemeVO;
import com.qinghe.server.mapper.SchemeMapper;
import com.qinghe.server.mapper.VersionMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.*;
import java.time.OffsetDateTime;
import java.util.*;

import static java.nio.charset.StandardCharsets.UTF_8;

@Component
@RequiredArgsConstructor
public class RegressionEvidence {
    private final ObjectMapper json;
    private final ParameterCsv csv;
    private final SchemeMapper schemes;
    private final VersionMapper versions;
    private final Map<String, Double> baseline = new LinkedHashMap<>();
    private Map<String, Double> calibrated;

    @PostConstruct
    void load() throws IOException {
        calibrated = csv.preset("regression/params_calibrated.csv");
        var resource = new ClassPathResource("qinghe/regression/baseline.csv");
        try (var rows = CSVFormat.DEFAULT.builder().setHeader().get().parse(new InputStreamReader(resource.getInputStream(), UTF_8))) {
            for (var row : rows) baseline.put(row.get("eventId"), Double.valueOf(row.get("dc")));
        }
    }

    // 一期原模型和原参数复用基准，其他组合核对服务端回归记录。
    public String requirePass(SchemeVO scheme) {
        var model = versions.model(scheme.getModelId());
        var params = versions.parameter(scheme.getParamId());
        String proof = schemes.evidence(scheme.getSchemeId());
        try {
            if (proof == null && model.versionCode().equals("xaj-a64808c")
                    && model.artifactRef().equals("xaj-service:a64808c") && calibrated.equals(params.getValues())) {
                proof = json.writeValueAsString(Map.of("verdict", "PASS", "source", "phase1-baseline",
                        "modelId", model.modelId(), "paramId", params.getParamId(),
                        "dc", baseline, "checkedAt", OffsetDateTime.now()));
            }
            if (proof != null && baseline.size() == 4) {
                var record = json.readTree(proof);
                boolean passed = "PASS".equals(record.path("verdict").asText())
                        && record.path("modelId").asLong() == model.modelId()
                        && record.path("paramId").asLong() == params.getParamId()
                        && baseline.entrySet().stream().allMatch(e ->
                        record.path("dc").path(e.getKey()).asDouble(Double.NaN) >= e.getValue() - 0.01);
                if (passed) return proof;
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        throw new SchemeService.Conflict("REGRESSION_REQUIRED", "目标模型和参数组合尚未通过回归验证");
    }
}
