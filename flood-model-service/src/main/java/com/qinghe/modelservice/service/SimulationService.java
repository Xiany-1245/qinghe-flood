package com.qinghe.modelservice.service;

import com.qinghe.engine.model.FloodModel;
import com.qinghe.modelservice.dto.SimulationInput;
import com.qinghe.modelservice.vo.ApiError;
import com.qinghe.modelservice.vo.SimulationStatus;
import com.qinghe.modelservice.vo.SimulationStatus.Point;
import com.qinghe.modelservice.vo.SimulationStatus.Receipt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.Executor;

@Service
public class SimulationService {
    private static final Logger log = LoggerFactory.getLogger(SimulationService.class);
    private static final String VERSION = "xaj-a64808c";
    private static final int CAPACITY = 256;
    private final FloodModel model;
    private final Executor executor;
    private final LinkedHashMap<String, Job> jobs = new LinkedHashMap<>();
    private long nextId = System.currentTimeMillis();

    private static class Job {
        final SimulationInput input;
        volatile SimulationStatus result;

        Job(long id, SimulationInput input) {
            this.input = input;
            this.result = new SimulationStatus(id, "QUEUED", VERSION, null, null);
        }

        void fail(String message) {
            result = new SimulationStatus(result.simulationId(), "FAILED", VERSION, null,
                    ApiError.of("MODEL_FAILED", message));
        }

        boolean finished() {
            return result.points() != null || result.error() != null;
        }
    }

    public SimulationService(FloodModel model, @Qualifier("applicationTaskExecutor") Executor executor) {
        this.model = model;
        this.executor = executor;
    }

    // 同一请求号只受理一次，重复提交返回原计算编号。
    public synchronized Receipt submit(String key, SimulationInput input) {
        var existing = jobs.get(key);
        if (existing != null) {
            if (!existing.input.equals(input)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "请求号已用于其他模拟输入");
            }
            var result = existing.result;
            return new Receipt(result.simulationId(), result.status());
        }
        if (!VERSION.equals(input.modelVersion())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "指定的模型版本不可用");
        }
        var data = ModelInput.from(input);
        var job = new Job(++nextId, input);
        executor.execute(() -> simulate(job, data));
        // 仅缓存近期任务，优先淘汰最早提交且已结束的任务。
        if (jobs.size() >= CAPACITY) {
            jobs.values().stream().filter(Job::finished).findFirst().ifPresent(jobs.values()::remove);
        }
        jobs.put(key, job);
        return new Receipt(job.result.simulationId(), "QUEUED");
    }

    public synchronized SimulationStatus find(long id) {
        return jobs.values().stream().map(job -> job.result)
                .filter(result -> result.simulationId() == id).findFirst()
                .orElseThrow(() -> new NoSuchElementException("计算编号不存在或已过期"));
    }

    // 运行整场新安江模型，按输入时刻返回出口断面流量。
    private void simulate(Job job, ModelInput data) {
        long id = job.result.simulationId();
        job.result = new SimulationStatus(id, "RUNNING", VERSION, null, null);
        try {
            var results = model.simulate(data.rows(), data.state(), data.params(), data.basin());
            if (results.size() != data.rows().size()) {
                job.fail("结果时段数不匹配");
                return;
            }
            List<Point> points = new ArrayList<>(results.size());
            for (int i = 0; i < results.size(); i++) {
                var result = results.get(i);
                double q = result.getSimulatedFlow();
                if (!result.getTime().equals(data.rows().get(i).getTime()) || !Double.isFinite(q) || q < 0) {
                    job.fail("第 " + (i + 1) + " 个时段模拟结果无效");
                    return;
                }
                points.add(new Point(job.input.observations().get(i).time(), q));
            }
            job.result = new SimulationStatus(id, "SUCCEEDED", VERSION, points, null);
        } catch (RuntimeException ex) {
            job.fail("模型计算失败，请按追踪号查看日志");
            log.error("模拟任务 {} 失败，追踪号 {}", id, job.result.error().traceId(), ex);
        }
    }
}
