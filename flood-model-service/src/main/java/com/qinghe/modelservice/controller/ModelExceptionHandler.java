package com.qinghe.modelservice.controller;

import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.qinghe.modelservice.vo.ApiError;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.util.NoSuchElementException;
import java.util.concurrent.RejectedExecutionException;

@RestControllerAdvice
public class ModelExceptionHandler {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiError> status(ResponseStatusException ex) {
        String code = switch (ex.getStatusCode().value()) {
            case 401 -> "UNAUTHENTICATED";
            case 404 -> "MODEL_VERSION_UNAVAILABLE";
            case 409 -> "CONFLICT";
            default -> "BAD_REQUEST";
        };
        return ResponseEntity.status(ex.getStatusCode()).body(ApiError.of(code, ex.getReason()));
    }

    @ExceptionHandler(RejectedExecutionException.class)
    ResponseEntity<ApiError> queueFull() {
        return ResponseEntity.status(503).body(ApiError.of("UNAVAILABLE", "模型计算队列已满"));
    }

    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<ApiError> notFound(NoSuchElementException ex) {
        return ResponseEntity.status(404).body(ApiError.of("NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiError> invalidInput(IllegalArgumentException ex) {
        return ResponseEntity.unprocessableEntity().body(ApiError.of("MODEL_INPUT_INVALID", ex.getMessage()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingRequestHeaderException.class,
            MethodArgumentTypeMismatchException.class, MethodArgumentNotValidException.class,
            HandlerMethodValidationException.class})
    ResponseEntity<ApiError> badRequest(Exception ex) {
        if (ex.getCause() instanceof UnrecognizedPropertyException unknown) {
            return ResponseEntity.unprocessableEntity().body(ApiError.of("MODEL_INPUT_INVALID",
                    "不接受字段 " + unknown.getPropertyName()));
        }
        return ResponseEntity.badRequest().body(ApiError.of("BAD_REQUEST", "请求格式错误或缺少必填项"));
    }
}
