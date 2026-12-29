package com.qinghe.server.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.ReviewService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import static com.qinghe.server.service.ReviewService.Action.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/forecasts/{taskId}")
public class ReviewController {
    private static final String KEY = "[A-Za-z0-9._:-]{1,80}";
    private final ReviewService service;

    public record Rejection(@NotBlank @Size(max = 512) String reason) {}

    @PostMapping("/submit")
    @RequireRole("FORECASTER")
    public JsonNode submit(@PathVariable @Positive long taskId, @RequestAttribute("currentUser") UserVO user,
                           @RequestHeader("Idempotency-Key") @Pattern(regexp = KEY) String key)
            throws JsonProcessingException {
        return service.review(taskId, user, key, SUBMIT, null);
    }

    @PostMapping("/reject")
    @RequireRole("LEADER")
    public JsonNode reject(@PathVariable @Positive long taskId, @RequestAttribute("currentUser") UserVO user,
                           @RequestHeader("Idempotency-Key") @Pattern(regexp = KEY) String key,
                           @Valid @RequestBody Rejection request) throws JsonProcessingException {
        return service.review(taskId, user, key, REJECT, request.reason());
    }

    @PostMapping("/issue")
    @RequireRole("LEADER")
    @ResponseStatus(HttpStatus.CREATED)
    public JsonNode issue(@PathVariable @Positive long taskId, @RequestAttribute("currentUser") UserVO user,
                          @RequestHeader("Idempotency-Key") @Pattern(regexp = KEY) String key)
            throws JsonProcessingException {
        return service.review(taskId, user, key, ISSUE, null);
    }
}
