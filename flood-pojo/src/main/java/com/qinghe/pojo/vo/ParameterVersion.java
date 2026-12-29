package com.qinghe.pojo.vo;

import lombok.Data;
import java.time.OffsetDateTime;
import java.util.Map;

@Data
public class ParameterVersion {
    private long paramId;
    private String versionCode;
    private Map<String, Double> values;
    private String reason;
    private OffsetDateTime createdAt;

    public record Delta(String name, double before, double after) {}
}
