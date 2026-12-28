package com.qinghe.server.controller;

import com.qinghe.pojo.vo.BatchVO;
import com.qinghe.pojo.vo.ObservationVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.QualityIssueVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.BatchQueryService;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;

@RestController
@RequestMapping("/api/v1")
public class BatchQueryController {
    private final BatchQueryService service;

    public BatchQueryController(BatchQueryService service) {
        this.service = service;
    }

    @RequireRole({"FORECASTER", "LEADER"})
    @GetMapping("/batches")
    public PageResult<BatchVO> batches(@RequestParam(defaultValue = "1") int page,
                                      @RequestParam(defaultValue = "20") int size,
                                      @RequestParam(required = false) Long eventId,
                                      @RequestParam(required = false) String status) {
        return service.batches(page, size, eventId, status);
    }

    @RequireRole({"FORECASTER", "LEADER"})
    @GetMapping("/batches/{batchId}")
    public BatchVO detail(@PathVariable long batchId) {
        return service.detail(batchId);
    }

    @RequireRole({"FORECASTER", "LEADER"})
    @GetMapping("/batches/{batchId}/observations")
    public PageResult<ObservationVO> observations(@PathVariable long batchId,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) OffsetDateTime from, @RequestParam(required = false) OffsetDateTime to,
            @RequestParam(required = false) Integer lineNo) {
        return service.observations(batchId, page, size, from, to, lineNo);
    }

    @RequireRole({"FORECASTER", "LEADER"})
    @GetMapping("/quality-issues")
    public PageResult<QualityIssueVO> issues(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(required = false) Long batchId,
            @RequestParam(required = false) Boolean resolved, @RequestParam(required = false) Boolean blocking) {
        return service.issues(page, size, batchId, resolved, blocking);
    }
}
