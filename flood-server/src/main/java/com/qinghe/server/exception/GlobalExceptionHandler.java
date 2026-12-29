package com.qinghe.server.exception;

import com.qinghe.server.service.SchemeService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import io.jsonwebtoken.JwtException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(SchemeService.Conflict.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ApiError schemeConflict(SchemeService.Conflict ex) {
        return ApiError.of(ex.code, ex.getMessage());
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ApiError duplicate() {
        return ApiError.of("CONFLICT", "记录已存在，请使用新的编号");
    }

    @ExceptionHandler(JwtException.class)
    ResponseEntity<ApiError> invalidToken() {
        return ResponseEntity.status(401).header("WWW-Authenticate", "Bearer")
                .body(ApiError.of("UNAUTHENTICATED", "凭据缺失、无效或已过期。"));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiError> statusError(ResponseStatusException ex) {
        String code = switch (ex.getStatusCode().value()) {
            case 401 -> "UNAUTHENTICATED";
            case 403 -> "FORBIDDEN";
            case 404 -> "NOT_FOUND";
            case 409 -> "CONFLICT";
            case 422 -> "VALIDATION_ERROR";
            default -> "REQUEST_ERROR";
        };
        return ResponseEntity.status(ex.getStatusCode()).body(ApiError.of(code, ex.getReason()));
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class,
            ServletRequestBindingException.class, MissingServletRequestPartException.class,
            MethodArgumentNotValidException.class, HandlerMethodValidationException.class,
            MethodArgumentTypeMismatchException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError invalidInput() {
        return ApiError.of("VALIDATION_ERROR", "输入不符合约束。");
    }
}
