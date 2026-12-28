package com.qinghe.server.controller;

import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.BatchImportService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/batches")
public class BatchController {
    private final BatchImportService service;

    public BatchController(BatchImportService service) {
        this.service = service;
    }

    @RequireRole("FORECASTER")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> upload(@RequestAttribute("currentUser") UserVO user,
                                    @RequestHeader("Idempotency-Key") String key,
                                    @RequestParam long eventId,
                                    @RequestParam MultipartFile file) throws IOException {
        var result = service.upload(user.userId(), key, eventId, file.getOriginalFilename(), file.getBytes());
        if (result.error() != null) {
            return ResponseEntity.unprocessableEntity().body(Map.of(
                    "code", "CSV_INVALID", "message", result.error(), "field", result.field(),
                    "traceId", UUID.randomUUID().toString(), "batchId", result.batch().batchId()));
        }
        return ResponseEntity.status(201).body(result.batch());
    }
}
