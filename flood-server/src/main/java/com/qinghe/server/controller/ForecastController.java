package com.qinghe.server.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.qinghe.pojo.dto.ForecastQuery;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.dto.ForecastRequest;
import com.qinghe.pojo.vo.ForecastDetail;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.ForecastService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import com.qinghe.server.exception.ApiError;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.net.URI;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/forecasts")
public class ForecastController {
    private final ForecastService service;

    @PostMapping
    @RequireRole("FORECASTER")
    public ResponseEntity<?> submit(@RequestAttribute("currentUser") UserVO user,
                                    @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9._:-]{1,80}") String key,
                                    @Valid @RequestBody ForecastRequest request) throws JsonProcessingException {
        var receipt = service.submit(user.userId(), key, request);
        if (receipt == null) {
            return ResponseEntity.unprocessableEntity().body(Map.of("code", "BATCH_BLOCKED",
                    "message", "当前批次未通过起报检查", "batchId", request.batchId(), "traceId", UUID.randomUUID()));
        }
        return ResponseEntity.accepted().location(URI.create("/api/v1/forecasts/" + receipt.taskId())).body(receipt);
    }

    @GetMapping
    @RequireRole({"FORECASTER", "LEADER"})
    public PageResult<ForecastDetail> list(@Valid @ModelAttribute ForecastQuery query) {
        return service.list(query);
    }

    @GetMapping("/{taskId}")
    @RequireRole({"FORECASTER", "LEADER"})
    public ForecastDetail detail(@PathVariable @Positive long taskId) {
        return service.detail(taskId);
    }

    @GetMapping("/{taskId}/errors.csv")
    @RequireRole("FORECASTER")
    public ResponseEntity<?> exportErrors(@PathVariable @Positive long taskId) throws IOException {
        var task = service.detail(taskId);
        if (task.getPoints() == null || task.getPoints().isEmpty()) {
            return ResponseEntity.status(409).body(ApiError.of("CONFLICT", "当前任务暂无可导出的计算结果"));
        }
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=errors-" + taskId + ".csv")
                .body(service.exportErrors(task));
    }
}
