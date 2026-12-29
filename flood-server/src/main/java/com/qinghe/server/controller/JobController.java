package com.qinghe.server.controller;

import com.qinghe.pojo.dto.JobRequest;
import com.qinghe.pojo.vo.JobVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.JobService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/jobs")
@RequiredArgsConstructor
public class JobController {
    private final JobService service;

    @GetMapping
    @RequireRole("ADMIN")
    public PageResult<JobVO> list(@RequestParam(defaultValue = "1") @Positive int page,
                                  @RequestParam(defaultValue = "20") @Positive @Max(100) int size) {
        return service.list(page, size);
    }

    @PostMapping
    @RequireRole("ADMIN")
    @ResponseStatus(HttpStatus.CREATED)
    public JobVO create(@RequestAttribute("currentUser") UserVO user, @RequestHeader("Idempotency-Key") String key,
                        @Valid @RequestBody JobRequest request) {
        return service.save(user.userId(), key, null, request);
    }

    @PutMapping("/{jobId}")
    @RequireRole("ADMIN")
    public JobVO update(@PathVariable @Positive long jobId, @RequestAttribute("currentUser") UserVO user,
                        @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody JobRequest request) {
        return service.save(user.userId(), key, jobId, request);
    }
}
