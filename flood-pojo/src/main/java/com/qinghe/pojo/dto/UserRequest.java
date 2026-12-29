package com.qinghe.pojo.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;

import static java.nio.charset.StandardCharsets.UTF_8;

public class UserRequest {
    public enum Role { FORECASTER, LEADER, ADMIN }

    public record Create(@NotBlank @Size(max = 64) String username,
                         @NotBlank @Size(max = 64) String displayName,
                         @NotNull Role role,
                         @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotBlank String password) {
        @JsonIgnore
        @AssertTrue
        public boolean isPasswordValid() {
            return password == null || password.getBytes(UTF_8).length <= 72;
        }
    }

    public record Update(@NotBlank @Size(max = 64) String displayName,
                         @NotNull Role role, @NotNull Boolean enabled,
                         @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password) {
        @JsonIgnore
        @AssertTrue
        public boolean isPasswordValid() {
            return password == null || !password.isBlank() && password.getBytes(UTF_8).length <= 72;
        }
    }
}
