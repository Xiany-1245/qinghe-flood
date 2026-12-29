package com.qinghe.server.controller;

import com.qinghe.pojo.dto.LoginDTO;
import com.qinghe.pojo.dto.UserRequest;
import com.qinghe.pojo.vo.LoginVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class AuthController {
    private final UserService users;

    @PostMapping("/auth/login")
    public LoginVO login(@RequestBody LoginDTO request) {
        return users.login(request);
    }

    @RequireRole({"FORECASTER", "LEADER", "ADMIN"})
    @GetMapping("/auth/me")
    public UserVO me(@RequestAttribute("currentUser") UserVO user) {
        return user;
    }

    @RequireRole("ADMIN")
    @GetMapping("/users")
    public PageResult<UserVO> list(@RequestParam(defaultValue = "1") @Positive int page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) int size,
            @RequestParam(required = false) @Pattern(regexp = "FORECASTER|LEADER|ADMIN") String role,
            @RequestParam(required = false) Boolean enabled) {
        return users.list(page, size, role, enabled);
    }

    @PostMapping("/users")
    @RequireRole("ADMIN")
    @ResponseStatus(HttpStatus.CREATED)
    public UserVO create(@RequestAttribute("currentUser") UserVO user, @RequestHeader("Idempotency-Key") String key,
                         @Valid @RequestBody UserRequest.Create input) {
        return users.create(user.userId(), key, input);
    }

    @PutMapping("/users/{userId}")
    @RequireRole("ADMIN")
    public UserVO update(@PathVariable @Positive long userId, @RequestAttribute("currentUser") UserVO user,
                         @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody UserRequest.Update input) {
        return users.update(user.userId(), key, userId, input);
    }
}
