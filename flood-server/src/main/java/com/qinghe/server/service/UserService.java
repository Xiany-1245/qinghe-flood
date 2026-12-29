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
import com.qinghe.pojo.dto.UserRequest;
import org.apache.commons.codec.digest.HmacAlgorithms;
import org.apache.commons.codec.digest.HmacUtils;
import org.springframework.beans.factory.annotation.Value;
import java.util.Map;
import java.util.UUID;

@Service
public class UserService {
    private final UserMapper users;
    private final PasswordEncoder passwords;
    private final JwtUtils jwt;
    private final String dummyHash;
    private final VersionAudit audit;
    private final String secret;

    public UserService(UserMapper users, PasswordEncoder passwords, JwtUtils jwt, VersionAudit audit,
                       @Value("${qinghe.jwt.secret}") String secret) {
        this.audit = audit;
        this.secret = secret;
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
        return new PageResult<>(users.list(role, enabled, size, (page - 1L) * size),
                page, size, users.count(role, enabled));
    }

    public UserVO create(long actor, String key, UserRequest.Create input) {
        var request = auditInput(input, key, input.password());
        return audit.write(actor, key, "USER_CREATE", input.username(), null, request, UserVO.class, () -> {
            users.insert(input.username(), input.displayName(), passwords.encode(input.password()), input.role().name());
            return users.find(input.username());
        });
    }

    public UserVO update(long actor, String key, long id, UserRequest.Update input) {
        var request = auditInput(input, key, input.password());
        String reason = input.password() == null ? null : "管理员重置密码";
        return audit.change(actor, key, "USER_UPDATE", id, reason, request, UserVO.class, () -> users.lock(id), () -> {
            // 至少保留一个可登录的管理员。
            if (actor == id && (!input.enabled() || input.role() != UserRequest.Role.ADMIN)
                    && users.admins().size() == 1) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "请先启用另一名管理员");
            }
            String hash = input.password() == null ? null : passwords.encode(input.password());
            users.update(id, input, hash);
            return users.lock(id);
        });
    }

    // 用请求号和带密钥的摘要识别重复提交，审计中不保存密码。
    private Object auditInput(Object input, String key, String password) {
        if (password == null) return input;
        var hmac = new HmacUtils(HmacAlgorithms.HMAC_SHA_256, secret);
        return Map.of("input", input, "tag", hmac.hmacHex("user:" + key + ":" + password));
    }
}
