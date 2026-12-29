package com.qinghe.server.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.qinghe.pojo.vo.ForecastDetail.Receipt;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.exception.ApiError;
import com.qinghe.server.service.ReplayService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/forecasts/{taskId}")
public class ReplayController {
    private static final String KEY = "[A-Za-z0-9._:-]{1,80}";
    private final ReplayService service;

    public record CompareRequest(@Positive long targetSchemeId) {}

    @PostMapping("/replay")
    @RequireRole("FORECASTER")
    public ResponseEntity<Receipt> replay(@PathVariable @Positive long taskId,
            @RequestAttribute("currentUser") UserVO user,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = KEY) String key) throws JsonProcessingException {
        return accepted(service.start(user.userId(), key, taskId, null));
    }

    @PostMapping("/compare")
    @RequireRole("FORECASTER")
    public ResponseEntity<Receipt> compare(@PathVariable @Positive long taskId,
            @RequestAttribute("currentUser") UserVO user,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = KEY) String key,
            @Valid @RequestBody CompareRequest request) throws JsonProcessingException {
        return accepted(service.start(user.userId(), key, taskId, request.targetSchemeId()));
    }

    private ResponseEntity<Receipt> accepted(Receipt receipt) {
        return ResponseEntity.accepted().location(URI.create("/api/v1/forecasts/" + receipt.taskId())).body(receipt);
    }

    @GetMapping("/differences")
    @RequireRole("FORECASTER")
    public ReplayService.Comparison differences(@PathVariable @Positive long taskId) {
        return service.differences(taskId);
    }

    @ExceptionHandler(ReplayService.Unavailable.class)
    ResponseEntity<ApiError> unavailable(ReplayService.Unavailable ex) {
        return ResponseEntity.status(ex.status).body(ApiError.of(ex.code, ex.getMessage()));
    }
}
