package com.qinghe.modelservice.config;

import com.qinghe.engine.model.FloodModel;
import com.qinghe.engine.model.XajModel;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Configuration
public class ModelConfig implements WebMvcConfigurer, HandlerInterceptor {
    private final byte[] token;

    public ModelConfig(@Value("${qinghe.model.token}") String token) {
        if (token.isBlank()) throw new IllegalArgumentException("模型服务令牌不能为空");
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    @Bean
    FloodModel floodModel() {
        return new XajModel();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/internal/**");
    }

    // 校验业务服务的独立调用令牌。
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.regionMatches(true, 0, "Bearer ", 0, 7)
                || !MessageDigest.isEqual(token, header.substring(7).getBytes(StandardCharsets.UTF_8))) {
            response.setHeader("WWW-Authenticate", "Bearer");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "模型服务令牌缺失或无效");
        }
        return true;
    }
}
