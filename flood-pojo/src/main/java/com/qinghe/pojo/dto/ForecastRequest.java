package com.qinghe.pojo.dto;

import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Set;

public record ForecastRequest(@Positive long batchId, @Positive long schemeId,
                              @NotNull OffsetDateTime forecastAt, Map<String, Double> initialState,
                              @Positive Long sourceId, @Size(max = 512) String changeReason) {
    @AssertTrue
    public boolean isStateValid() {
        return initialState == null || initialState.keySet().equals(Set.of("WU","WL","WD","S","QS","QI","QG"))
                && initialState.values().stream().allMatch(v -> v != null && Double.isFinite(v) && v >= 0);
    }

    @AssertTrue
    public boolean isReasonValid() {
        return changeReason == null ? initialState == null && sourceId == null : !changeReason.isBlank();
    }
}
