package com.qinghe.modelservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.qinghe.engine.utils.ModelParamsCsvReader;
import com.qinghe.engine.utils.ObservationCsvReader;
import com.qinghe.modelservice.dto.SimulationInput;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"qinghe.model.token=test-service-only", "server.address=127.0.0.1"})
class SimulationHttpTest {
    private static final String PATH = "/internal/v1/simulations";
    private static final Path DATA = Path.of("../flood-engine/src/test/resources");
    @Autowired TestRestTemplate http;
    @Autowired ObjectMapper json;
    private ObjectNode input;
    private HttpHeaders headers;

    // 读取一期第四场样本，只提交面雨量和蒸发量。
    @BeforeEach
    void prepare() throws Exception {
        var parameters = new HashMap<String, Double>();
        ModelParamsCsvReader.readRanges(DATA.resolve("regression/params_calibrated.csv"))
                .forEach((name, range) -> parameters.put(name, range.initial()));
        var rows = ObservationCsvReader.read(DATA.resolve("events/event4.csv")).stream()
                .map(r -> new SimulationInput.WeatherPoint(r.getTime().atOffset(ZoneOffset.ofHours(8)),
                        r.getRainfall(), r.getEvaporation())).toList();
        input = json.valueToTree(new SimulationInput("xaj-a64808c", new SimulationInput.Basin(2000.0, 6),
                parameters, Map.of("WU", 20.0, "WL", 13.2, "WD", 0.0, "S", 25.0,
                "QS", 0.5, "QI", 3.0, "QG", 6.0), rows));
        headers = new HttpHeaders();
        headers.setBearerAuth("test-service-only");
        headers.set("Idempotency-Key", UUID.randomUUID().toString());
    }

    private ResponseEntity<JsonNode> submit() {
        return http.postForEntity(PATH, new HttpEntity<>(input, headers), JsonNode.class);
    }

    private ResponseEntity<JsonNode> get(String path) {
        return http.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
    }

    @Test
    void compareAllPeriodsWithPhaseOne() throws Exception {
        var accepted = submit();
        assertEquals(202, accepted.getStatusCode().value(), () -> String.valueOf(accepted.getBody()));
        var receipt = accepted.getBody();
        assertEquals("QUEUED", receipt.get("status").asText());
        String location = PATH + "/" + receipt.get("simulationId").asLong();
        assertEquals(location, accepted.getHeaders().getFirst("Location"));
        assertEquals(receipt.get("simulationId"), submit().getBody().get("simulationId"));

        JsonNode result = null;
        for (int attempt = 0; attempt < 100; attempt++) {
            var response = get(location);
            assertEquals(200, response.getStatusCode().value());
            result = response.getBody();
            if (result.has("points") || result.has("error")) break;
            Thread.sleep(20);
        }
        assertEquals("SUCCEEDED", result.path("status").asText());
        assertFalse(result.has("error"));
        var expected = Files.readAllLines(Path.of("../results/event4_validation.csv"));
        var points = result.get("points");
        assertEquals(40, points.size());
        for (int i = 0; i < points.size(); i++) {
            var point = points.get(i);
            String[] row = expected.get(i + 1).split(",");
            assertEquals(OffsetDateTime.parse(row[0].replace(' ', 'T') + "+08:00"),
                    OffsetDateTime.parse(point.get("time").asText()));
            assertEquals(Double.parseDouble(row[2]), point.get("simulatedQ").asDouble(), 1e-10);
        }
        ((ObjectNode) input.get("basin")).put("areaKm2", 1500);
        assertEquals(409, submit().getStatusCode().value());
    }

    @Test
    void healthAndAuthentication() {
        assertEquals("UP", http.getForObject("/health", JsonNode.class).path("status").asText());
        assertEquals(401, http.getForEntity(PATH + "/1", String.class).getStatusCode().value());
        assertEquals(404, get(PATH + "/1").getStatusCode().value());
        headers.remove("Idempotency-Key");
        assertEquals(400, submit().getStatusCode().value());
        headers.setBearerAuth("invalid");
        assertEquals(401, get(PATH + "/1").getStatusCode().value());
    }

    @Test
    void rejectUnknownVersionAndObservedFlow() {
        input.put("modelVersion", "unknown");
        var unavailable = submit();
        assertEquals(404, unavailable.getStatusCode().value());
        assertEquals("MODEL_VERSION_UNAVAILABLE", unavailable.getBody().path("code").asText());
        input.put("modelVersion", "xaj-a64808c");
        ((ObjectNode) input.at("/observations/0")).put("observedQ", 8.6);
        var invalid = submit();
        assertEquals(422, invalid.getStatusCode().value());
        assertEquals("MODEL_INPUT_INVALID", invalid.getBody().path("code").asText());
    }

    @Test
    void rejectInvalidRequestFields() {
        assertEquals(400, get(PATH + "/0").getStatusCode().value());
        headers.set("Idempotency-Key", "bad key");
        assertEquals(400, submit().getStatusCode().value());
        headers.set("Idempotency-Key", "check-fields");
        ((ObjectNode) input.at("/observations/0")).remove("emMm");
        assertEquals(400, submit().getStatusCode().value());
    }

    @Test
    void rejectInvalidCombinationsAndTimeSteps() {
        var params = (ObjectNode) input.get("parameters");
        params.put("KI", 0.95);
        assertEquals(422, submit().getStatusCode().value());
        params.put("KI", 0.2).put("KE", 1);
        assertEquals(422, submit().getStatusCode().value());
        params.put("KE", 10);
        ((ObjectNode) input.at("/observations/1")).put("time", "2023-08-27T01:00:00+08:00");
        assertEquals(422, submit().getStatusCode().value());
    }
}
