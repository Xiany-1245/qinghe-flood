package com.qinghe.server.client;

import com.qinghe.pojo.dto.SimulationRequest;
import com.qinghe.pojo.vo.SimulationResult;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.PostExchange;

public interface ModelClient {
    @GetExchange("/health")
    SimulationResult.Health health();

    @PostExchange("/internal/v1/simulations")
    SimulationResult.Receipt submit(@RequestHeader("Idempotency-Key") String key,
                                    @RequestBody SimulationRequest request);

    @GetExchange("/internal/v1/simulations/{id}")
    SimulationResult find(@PathVariable("id") long id);
}
