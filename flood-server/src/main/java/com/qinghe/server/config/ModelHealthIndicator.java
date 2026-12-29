package com.qinghe.server.config;

import com.qinghe.server.client.ModelClient;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.actuate.health.AbstractHealthIndicator;
import org.springframework.boot.actuate.health.Health;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ModelHealthIndicator extends AbstractHealthIndicator {
    private final ModelClient model;

    @Override
    protected void doHealthCheck(Health.Builder builder) {
        builder.status(model.health().status());
    }
}
