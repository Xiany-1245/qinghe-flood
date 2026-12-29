package com.qinghe.server.service;

import com.qinghe.pojo.dto.VersionRequest;
import com.qinghe.pojo.vo.ModelVersion;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.ParameterVersion;
import com.qinghe.pojo.vo.ParameterVersion.Delta;
import com.qinghe.server.mapper.VersionMapper;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
@ConfigurationProperties(prefix = "qinghe.model")
@RequiredArgsConstructor
public class VersionService {
    private final VersionMapper mapper;
    private final VersionAudit audit;
    private final ParameterCsv csv;

    @Setter
    private Map<String, String> artifacts;

    // 核对模型版本和部署制品。
    public boolean available(String version, String artifact) {
        return artifacts != null && version != null && artifact != null && artifact.equals(artifacts.get(version));
    }

    public PageResult<ModelVersion> models(int page, int size) {
        return new PageResult<>(mapper.models((page - 1L) * size, size), page, size, mapper.modelCount());
    }

    public ModelVersion register(long actor, String key, VersionRequest.Model input) {
        return audit.write(actor, key, "MODEL_REGISTER", input.versionCode(), null, input, ModelVersion.class, () -> {
            if (!available(input.versionCode(), input.artifactRef())) {
                throw new ResponseStatusException(NOT_FOUND, "部署配置中没有该模型制品");
            }
            mapper.addModel(input);
            return mapper.modelByCode(input.versionCode());
        });
    }

    public PageResult<ParameterVersion> parameters(int page, int size) {
        return new PageResult<>(mapper.parameters((page - 1L) * size, size), page, size, mapper.parameterCount());
    }

    public ParameterVersion parameter(long id) {
        var version = mapper.parameter(id);
        if (version == null) throw new ResponseStatusException(NOT_FOUND, "参数版本不存在");
        return version;
    }

    public List<Delta> diff(long base, Map<String, Double> values) {
        var previous = parameter(base).getValues();
        return values.entrySet().stream().sorted(Map.Entry.comparingByKey()).filter(e -> !e.getValue().equals(previous.get(e.getKey())))
                .map(e -> new Delta(e.getKey(), previous.get(e.getKey()), e.getValue())).toList();
    }

    // 录入、编辑和 CSV 导入都新增版本。
    public ParameterVersion save(long actor, String key, VersionRequest.Parameters input) {
        csv.validate(input.values(), mapper.stepHours());
        var changes = input.baseParamId() == null ? List.of() : diff(input.baseParamId(), input.values());
        var request = Map.of("input", input, "changes", changes);
        return audit.write(actor, key, "PARAM_CREATE", input.versionCode(), input.reason(), request,
                ParameterVersion.class, () -> {
                    mapper.addParameters(input);
                    return mapper.parameterByCode(input.versionCode());
                });
    }
}
