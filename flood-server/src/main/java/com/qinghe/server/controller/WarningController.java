package com.qinghe.server.controller;

import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.pojo.vo.WarningVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.exception.ApiError;
import com.qinghe.server.service.WarningService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/warnings")
public class WarningController {
    private final WarningService service;

    @GetMapping
    @RequireRole({"FORECASTER", "LEADER"})
    public PageResult<WarningVO> list(@RequestParam(defaultValue = "1") @Positive int page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) int size,
            @RequestParam(required = false) @Pattern(regexp = "ALERT|GUARANTEE") String severity,
            @RequestParam(required = false) Boolean handled) {
        return service.list(page, size, severity, handled);
    }

    public record HandleRequest(@NotBlank @Size(max = 512) String opinion) {}

    @PostMapping("/{taskId}/handle")
    @RequireRole({"FORECASTER", "LEADER"})
    public ResponseEntity<?> handle(@PathVariable @Positive long taskId,
            @RequestAttribute("currentUser") UserVO user,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9._:-]{1,80}") String key,
            @Valid @RequestBody HandleRequest request) {
        var result = service.handle(taskId, user.userId(), key, request.opinion());
        if (result.conflict() != null) {
            return ResponseEntity.status(409).body(ApiError.of("CONFLICT", result.conflict()));
        }
        if (result.warning() == null) {
            return ResponseEntity.status(404).body(ApiError.of("NOT_FOUND", "该任务没有预警记录"));
        }
        return ResponseEntity.ok(result.warning());
    }
}
