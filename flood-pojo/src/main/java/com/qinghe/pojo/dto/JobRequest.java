package com.qinghe.pojo.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.*;

public record JobRequest(@NotBlank @Size(max = 64) String code,
                         @NotNull Kind kind,
                         @NotBlank @Size(max = 96) @Pattern(regexp = "\\S+(?: +\\S+){5}") String cronExpr,
                         @NotBlank @Size(max = 64) String zoneId,
                         @NotNull Boolean enabled,
                         @Positive Long schemeId, @Positive Long eventId) {
    public enum Kind { QC, FORECAST, REMIND, HEALTH, REPORT }

    // 只有自动起报计划需要绑定方案和场次。
    @JsonIgnore
    @AssertTrue
    public boolean isBindingValid() {
        return kind == Kind.FORECAST ? schemeId != null && eventId != null : schemeId == null && eventId == null;
    }
}
