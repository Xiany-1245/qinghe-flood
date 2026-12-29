package com.qinghe.server.controller;

import com.qinghe.pojo.dto.SchemeRequest;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.SchemeVO;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.SchemeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/schemes")
@RequiredArgsConstructor
public class SchemeController {
    private final SchemeService service;

    @GetMapping
    @RequireRole({"ADMIN", "FORECASTER", "LEADER"})
    public PageResult<SchemeVO> list(@RequestAttribute("currentUser") UserVO user,
            @RequestParam(defaultValue = "1") @Positive int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) @Size(min = 1, max = 48) String code,
            @RequestParam(required = false) @Pattern(regexp = "DRAFT|TRIAL|ACTIVE|DISABLED") String status) {
        return service.list(page, size, code, status, user.role().equals("FORECASTER"));
    }

    @GetMapping("/{id}")
    @RequireRole({"ADMIN", "FORECASTER", "LEADER"})
    public SchemeVO detail(@PathVariable @Positive long id, @RequestAttribute("currentUser") UserVO user) {
        return service.detail(id, user.role().equals("FORECASTER"));
    }

    @PostMapping
    @RequireRole("ADMIN")
    @ResponseStatus(HttpStatus.CREATED)
    public SchemeVO create(@RequestAttribute("currentUser") UserVO user, @RequestHeader("Idempotency-Key") String key,
                           @Valid @RequestBody SchemeRequest request) {
        return service.save(user.userId(), key, null, request);
    }

    @PostMapping("/{id}/revisions")
    @RequireRole("ADMIN")
    @ResponseStatus(HttpStatus.CREATED)
    public SchemeVO revise(@RequestAttribute("currentUser") UserVO user, @RequestHeader("Idempotency-Key") String key,
                           @PathVariable @Positive long id, @Valid @RequestBody SchemeRequest request) {
        return service.save(user.userId(), key, id, request);
    }

    @PostMapping("/{id}/transitions")
    @RequireRole("ADMIN")
    public SchemeVO transition(@RequestAttribute("currentUser") UserVO user, @RequestHeader("Idempotency-Key") String key,
                               @PathVariable @Positive long id, @Valid @RequestBody SchemeRequest.Transition request) {
        return service.transition(user.userId(), key, id, request);
    }

    @DeleteMapping("/{id}")
    @RequireRole("ADMIN")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestAttribute("currentUser") UserVO user, @RequestHeader("Idempotency-Key") String key,
                       @PathVariable @Positive long id) {
        service.delete(user.userId(), key, id);
    }
}
