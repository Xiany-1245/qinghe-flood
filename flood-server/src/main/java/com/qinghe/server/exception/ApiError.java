package com.qinghe.server.exception;

import java.util.UUID;

public record ApiError(String code, String message, String traceId) {
    public static ApiError of(String code, String message) {
        return new ApiError(code, message, UUID.randomUUID().toString());
    }
}
