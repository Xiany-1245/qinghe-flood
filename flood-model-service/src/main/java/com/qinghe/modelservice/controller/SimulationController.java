package com.qinghe.modelservice.controller;

import com.qinghe.modelservice.dto.SimulationInput;
import com.qinghe.modelservice.service.SimulationService;
import com.qinghe.modelservice.vo.SimulationStatus;
import com.qinghe.modelservice.vo.SimulationStatus.Receipt;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.Map;

@RestController
public class SimulationController {
    private static final String PATH = "/internal/v1/simulations";
    private final SimulationService service;

    public SimulationController(SimulationService service) {
        this.service = service;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "checkedAt", OffsetDateTime.now());
    }

    @PostMapping(PATH)
    public ResponseEntity<Receipt> submit(
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9._:-]{1,80}") String key,
            @Valid @RequestBody SimulationInput input) {
        var receipt = service.submit(key, input);
        return ResponseEntity.accepted().location(URI.create(PATH + "/" + receipt.simulationId())).body(receipt);
    }

    @GetMapping(PATH + "/{simulationId}")
    public SimulationStatus find(@PathVariable @Positive long simulationId) {
        return service.find(simulationId);
    }
}
