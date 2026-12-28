package com.qinghe.server.config;

import com.qinghe.server.mapper.UserMapper;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Component
@ConditionalOnProperty(name = "qinghe.demo.enabled", havingValue = "true")
class DemoAccounts implements ApplicationRunner {
    private final UserMapper users;
    private final PasswordEncoder encoder;
    private final Environment env;

    DemoAccounts(UserMapper users, PasswordEncoder encoder, Environment env) {
        this.users = users;
        this.encoder = encoder;
        this.env = env;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        create("forecaster", "演示预报员");
        create("leader", "演示值班长");
        create("admin", "演示管理员");
    }

    private void create(String username, String name) {
        if (users.find(username) != null) return;
        String password = env.getRequiredProperty("qinghe.demo." + username);
        if (password.isBlank()) throw new IllegalStateException("演示密码不能为空");
        users.insert(username, name, encoder.encode(password), username.toUpperCase(Locale.ROOT));
    }
}
