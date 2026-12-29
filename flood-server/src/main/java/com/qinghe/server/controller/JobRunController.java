package com.qinghe.server.controller;

import com.qinghe.pojo.dto.RunQuery;
import com.qinghe.pojo.vo.JobRunVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.JobRunService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class JobRunController {
    private final JobRunService service;

    @PostMapping("/jobs/{jobId}/runs")
    @RequireRole("ADMIN")
    public ResponseEntity<JobRunVO> run(@PathVariable @Positive long jobId,
            @RequestAttribute("currentUser") UserVO user, @RequestHeader("Idempotency-Key") String key) {
        var run = service.submit(user.userId(), key, jobId);
        return ResponseEntity.accepted().location(URI.create("/api/v1/job-runs/" + run.runId())).body(run);
    }

    @GetMapping("/job-runs/{runId}")
    @RequireRole("ADMIN")
    public JobRunVO detail(@PathVariable @Positive long runId) {
        return service.detail(runId);
    }

    @GetMapping("/job-runs")
    @RequireRole("ADMIN")
    public PageResult<JobRunVO> list(@Valid @ModelAttribute RunQuery query) {
        return service.list(query);
    }
}
