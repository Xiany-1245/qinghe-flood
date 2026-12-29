package com.qinghe.server.interceptor;

import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.mapper.UserMapper;
import com.qinghe.server.utils.JwtUtils;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Instant;
import java.util.Arrays;

@Component
public class TokenInterceptor implements HandlerInterceptor {
    private final JwtUtils jwt;
    private final UserMapper users;

    public TokenInterceptor(JwtUtils jwt, UserMapper users) {
        this.jwt = jwt;
        this.users = users;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)
                || header.substring(7).isBlank()) {
            throw new JwtException("缺少登录令牌");
        }
        var user = authenticate(header.substring(7)).user();

        // 未标明允许角色的业务接口默认拒绝访问。
        var roles = handler instanceof HandlerMethod method ? method.getMethodAnnotation(RequireRole.class) : null;
        if (roles == null || !Arrays.asList(roles.value()).contains(user.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "当前身份没有此操作权限。");
        }
        request.setAttribute("currentUser", user);
        return true;
    }

    public record Login(UserVO user, Instant expiresAt) {}

    // HTTP 和 WebSocket 共用登录校验。
    public Login authenticate(String token) {
        var claims = jwt.parse(token);
        var user = users.find(claims.getSubject());
        if (claims.getExpiration() == null || user == null || !user.enabled()
                || !Long.toString(user.userId()).equals(claims.get("uid"))
                || !Long.toString(user.authVersion()).equals(claims.getOrDefault("ver", "0"))
                || !user.role().equals(claims.get("role"))) {
            throw new JwtException("登录身份已失效");
        }
        return new Login(user, claims.getExpiration().toInstant());
    }

    public boolean active(Login login) {
        return Instant.now().isBefore(login.expiresAt()) && login.user().equals(users.find(login.user().username()));
    }
}
