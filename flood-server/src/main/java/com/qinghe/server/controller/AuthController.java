package com.qinghe.server.controller;

import com.qinghe.pojo.dto.LoginDTO;
import com.qinghe.pojo.vo.LoginVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.service.UserService;
import com.qinghe.server.annotation.RequireRole;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class AuthController {
    private final UserService users;

    public AuthController(UserService users) {
        this.users = users;
    }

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
    public PageResult<UserVO> list(@RequestParam(defaultValue = "1") int page,
                                   @RequestParam(defaultValue = "20") int size,
                                   @RequestParam(required = false) String role,
                                   @RequestParam(required = false) Boolean enabled) {
        return users.list(page, size, role, enabled);
    }
}
