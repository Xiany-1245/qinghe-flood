package com.qinghe.server.client;

import com.qinghe.pojo.dto.SimulationRequest;
import com.qinghe.pojo.vo.SimulationResult;
import com.qinghe.server.service.ModelService;
import org.apache.commons.csv.CSVFormat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.client.HttpClientErrorException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = "qinghe.demo.enabled=false")
class ModelClientIT {
    @Autowired ModelClient client;
    @Autowired ModelService service;

    // 使用第四场洪水联调业务客户端与独立模型服务。
    @Test
    void simulateEvent4() throws Exception {
        assertEquals("UP", client.health().status());
        String key = UUID.randomUUID().toString();
        var input = event4();
        var result = service.simulate(key, input);
        assertEquals(SimulationResult.Status.SUCCEEDED, result.status());
        assertEquals(result.simulationId(), client.submit(key, input).simulationId());

        var expected = Files.readAllLines(Path.of("../results/event4_validation.csv"));
        assertEquals(40, result.points().size());
        for (int i = 0; i < result.points().size(); i++) {
            var point = result.points().get(i);
            assertEquals(input.observations().get(i).time(), point.time());
            assertEquals(Double.parseDouble(expected.get(i + 1).split(",")[2]), point.simulatedQ(), 1e-10);
        }
    }

    @Test
    void forwardVersionError() throws IOException {
        var input = event4();
        var invalid = new SimulationRequest("unknown", input.basin(), input.parameters(),
                input.initialState(), input.observations());
        var error = assertThrows(HttpClientErrorException.class,
                () -> client.submit(UUID.randomUUID().toString(), invalid));
        assertEquals(404, error.getStatusCode().value());
        assertTrue(error.getResponseBodyAsString().contains("MODEL_VERSION_UNAVAILABLE"));
    }

    private SimulationRequest event4() throws IOException {
        Path data = Path.of("../flood-engine/src/test/resources");
        var csv = CSVFormat.DEFAULT.builder().setHeader().get();
        Map<String, Double> params = new HashMap<>();
        try (var rows = csv.parse(Files.newBufferedReader(data.resolve("regression/params_calibrated.csv"), UTF_8))) {
            for (var row : rows) params.put(row.get("参数"), Double.valueOf(row.get("参数值")));
        }
        List<SimulationRequest.WeatherPoint> points = new ArrayList<>();
        try (var rows = csv.parse(Files.newBufferedReader(data.resolve("events/event4.csv"), UTF_8))) {
            for (var row : rows) {
                var time = LocalDateTime.parse(row.get(0).replace(' ', 'T')).atOffset(ZoneOffset.ofHours(8));
                points.add(new SimulationRequest.WeatherPoint(time,
                        Double.parseDouble(row.get("面雨量P(mm)")), Double.parseDouble(row.get("蒸发皿EM(mm)"))));
            }
        }
        return new SimulationRequest("xaj-a64808c", new SimulationRequest.Basin(2000, 6), params,
                Map.of("WU", 20.0, "WL", 13.2, "WD", 0.0, "S", 25.0, "QS", 0.5, "QI", 3.0, "QG", 6.0), points);
    }
}
