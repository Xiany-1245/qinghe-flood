package com.qinghe.server.config;

import com.qinghe.pojo.dto.SchemeRequest;
import com.qinghe.pojo.dto.VersionRequest;
import com.qinghe.pojo.vo.ParameterVersion;
import com.qinghe.server.mapper.SchemeMapper;
import com.qinghe.server.mapper.VersionMapper;
import com.qinghe.server.service.ParameterCsv;
import com.qinghe.server.service.RegressionEvidence;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.Map;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "qinghe.demo.enabled", havingValue = "true")
public class DemoSchemes implements ApplicationRunner {
    private final VersionMapper versions;
    private final SchemeMapper schemes;
    private final ParameterCsv csv;
    private final RegressionEvidence evidence;

    // 预置青河标准方案和初始参数对比方案。
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(ApplicationArguments args) throws IOException {
        String version = "xaj-a64808c";
        if (versions.modelByCode(version) == null) {
            versions.addModel(new VersionRequest.Model(version, "xaj-service:a64808c"));
        }
        long model = versions.modelByCode(version).modelId();
        var standard = preset("V1.0", "一期率定参数", "regression/params_calibrated.csv");
        var initial = preset("V0.1", "一期初始参数", "params_initial.csv");
        if (schemes.latest("QH-BASE") == 0) {
            schemes.insert(new SchemeRequest("QH-BASE", "青河流域标准预报方案", model,
                    standard.getParamId(), "QH-CSV", null), 1);
            long id = schemes.insertedId();
            schemes.activate(id, evidence.requirePass(schemes.detail(id)), schemes.defaultId() == null);
        }
        if (schemes.latest("QH-INITIAL") == 0) {
            schemes.insert(new SchemeRequest("QH-INITIAL", "青河初始参数对比方案", model,
                    initial.getParamId(), "QH-CSV", null), 1);
            schemes.changeStatus(schemes.insertedId(), "TRIAL");
        }
    }

    private ParameterVersion preset(String code, String reason, String file) throws IOException {
        var existing = versions.parameterByCode(code);
        if (existing != null) return existing;
        Map<String, Double> values = csv.preset(file);
        versions.addParameters(new VersionRequest.Parameters(code, values, reason, null));
        return versions.parameterByCode(code);
    }
}
