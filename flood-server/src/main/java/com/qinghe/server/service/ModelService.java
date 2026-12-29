package com.qinghe.server.service;

import com.qinghe.pojo.dto.SimulationRequest;
import com.qinghe.pojo.vo.SimulationResult;
import com.qinghe.server.client.ModelClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.concurrent.TimeoutException;

@Service
public class ModelService {
    private final ModelClient client;
    private final Duration timeout;

    public ModelService(ModelClient client, @Value("${qinghe.model.timeout}") Duration timeout) {
        this.client = client;
        this.timeout = timeout;
    }

    // 由后台起报任务调用，同一次计算始终轮询同一个编号。
    public SimulationResult simulate(String key, SimulationRequest request)
            throws InterruptedException, TimeoutException {
        long deadline = System.nanoTime() + timeout.toNanos();
        long id = client.submit(key, request).simulationId();
        while (System.nanoTime() < deadline) {
            var result = client.find(id);
            if (result.simulationId() != id || !request.modelVersion().equals(result.modelVersion())) {
                throw new RestClientException("模型返回的计算编号或版本不匹配");
            }
            switch (result.status()) {
                case SUCCEEDED -> {
                    checkPoints(request, result);
                    return result;
                }
                case FAILED -> { return result; }
                case QUEUED, RUNNING -> Thread.sleep(500);
            }
        }
        throw new TimeoutException("模型计算超时，计算编号 " + id);
    }

    // 核对模拟结果与起报时间轴。
    private void checkPoints(SimulationRequest request, SimulationResult result) {
        var points = result.points();
        var observations = request.observations();
        if (points == null || points.size() != observations.size()) {
            throw new RestClientException("模型返回的时段数不匹配");
        }
        for (int i = 0; i < points.size(); i++) {
            var point = points.get(i);
            if (!observations.get(i).time().isEqual(point.time())
                    || !Double.isFinite(point.simulatedQ()) || point.simulatedQ() < 0) {
                throw new RestClientException("第 " + (i + 1) + " 个时段的时间或流量无效");
            }
        }
    }
}
