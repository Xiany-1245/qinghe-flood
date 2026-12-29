package com.qinghe.server.controller;

import com.qinghe.pojo.vo.DailyReportVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.exception.ApiError;
import com.qinghe.server.service.MonitorService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;

import static com.qinghe.server.service.MonitorService.ZONE;

@RestController
@RequiredArgsConstructor
public class MonitorController {
    private final MonitorService service;

    @GetMapping("/health")
    public ResponseEntity<?> health() {
        if (!service.services().values().stream().allMatch("UP"::equals)) {
            return ResponseEntity.status(503).body(ApiError.of("UNAVAILABLE", "服务暂不可用"));
        }
        return ResponseEntity.ok(Map.of("status", "UP", "checkedAt", OffsetDateTime.now(ZONE)));
    }

    @GetMapping("/api/v1/monitor")
    @RequireRole("ADMIN")
    public ResponseEntity<?> monitor(@RequestParam(required = false) OffsetDateTime from,
                                     @RequestParam(required = false) OffsetDateTime to) {
        var end = to == null ? OffsetDateTime.now(ZONE) : to;
        if (from == null) {
            from = to == null ? LocalDate.now(ZONE).atStartOfDay(ZONE).toOffsetDateTime() : end.minusDays(1);
        }
        if (!from.isBefore(end)) {
            return ResponseEntity.badRequest().body(ApiError.of("VALIDATION_ERROR", "开始时间须早于结束时间"));
        }
        return ResponseEntity.ok(service.monitor(from, end));
    }

    @GetMapping("/api/v1/daily-reports")
    @RequireRole("ADMIN")
    public PageResult<DailyReportVO> list(@RequestParam(required = false) LocalDate date,
            @RequestParam(defaultValue = "1") @Positive int page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) int size) {
        return service.list(date, page, size);
    }

    @GetMapping("/api/v1/daily-reports/{runId}/export")
    @RequireRole("ADMIN")
    public ResponseEntity<?> export(@PathVariable @Positive long runId) throws IOException {
        byte[] data = service.export(runId);
        if (data == null) return ResponseEntity.status(404).body(ApiError.of("NOT_FOUND", "日报不存在"));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=daily-report-" + runId + ".csv")
                .body(data);
    }
}
