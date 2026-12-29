package com.qinghe.pojo.dto;

import jakarta.validation.constraints.*;
import java.util.Map;

public class VersionRequest {
    public record Model(@NotBlank @Size(max = 64) String versionCode,
                        @NotBlank @Size(max = 512) String artifactRef) {}

    public record Parameters(@NotBlank @Size(max = 64) String versionCode,
                             @NotNull Map<String, Double> values,
                             @NotBlank @Size(max = 512) String reason,
                             @Positive Long baseParamId) {}
}
