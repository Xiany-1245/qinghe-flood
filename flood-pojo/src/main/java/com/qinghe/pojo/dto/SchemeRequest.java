package com.qinghe.pojo.dto;

import jakarta.validation.constraints.*;

public record SchemeRequest(@NotBlank @Size(max = 48) String code,
                            @NotBlank @Size(max = 100) String name,
                            @Positive long modelId, @Positive long paramId,
                            @NotBlank @Size(max = 128) String sourceRef,
                            @Size(max = 512) String reason) {

    public enum Action { TRIAL, ACTIVATE, DISABLE, SET_DEFAULT, ROLLBACK }

    public record Transition(@NotNull Action action, @NotBlank @Size(max = 512) String reason) {}
}
