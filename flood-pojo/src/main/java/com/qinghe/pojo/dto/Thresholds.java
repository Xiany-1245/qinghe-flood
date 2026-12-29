package com.qinghe.pojo.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.*;

public record Thresholds(@NotNull @PositiveOrZero Double warnQ, @NotNull @Positive Double guaranteeQ) {
    @JsonIgnore
    @AssertTrue
    public boolean isOrdered() {
        return warnQ == null || guaranteeQ == null || Double.isFinite(guaranteeQ) && warnQ < guaranteeQ;
    }
}
