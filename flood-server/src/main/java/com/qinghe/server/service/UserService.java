package com.qinghe.server.service;

import com.qinghe.pojo.dto.LoginDTO;
import com.qinghe.pojo.vo.LoginVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.mapper.UserMapper;
import com.qinghe.server.utils.JwtUtils;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;

@Service
public class UserService {
    private final UserMapper users;
    private final PasswordEncoder passwords;
    private final JwtUtils jwt;
    private final String dummyHash;

    public UserService(UserMapper users, PasswordEncoder passwords, JwtUtils jwt) {
        this.users = users;
        this.passwords = passwords;
        this.jwt = jwt;
        // 用户不存在时也执行一次密码校验。
        dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    public LoginVO login(LoginDTO request) {
        String username = request.username();
        String password = request.password();
        if (username == null || username.isBlank() || username.length() > 64
                || password == null || password.isBlank() || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("登录参数不合法");
        }
        UserVO user = users.find(username);
        String hash = user == null ? dummyHash : users.passwordHash(user.userId());
        if (!passwords.matches(password, hash) || user == null || !user.enabled()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误，或账号已停用。");
        }
        return new LoginVO(jwt.generate(user), "Bearer", jwt.expiresIn(), user);
    }

    public PageResult<UserVO> list(int page, int size, String role, Boolean enabled) {
        if (page < 1 || size < 1 || size > 100
                || (role != null && !Set.of("FORECASTER", "LEADER", "ADMIN").contains(role))) {
            throw new IllegalArgumentException("分页参数或角色不合法");
        }
        return new PageResult<>(users.list(role, enabled, size, (page - 1L) * size),
                page, size, users.count(role, enabled));
    }
}
