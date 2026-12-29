package com.qinghe.server.controller;

import com.qinghe.pojo.dto.VersionRequest;
import com.qinghe.pojo.vo.*;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.ParameterCsv;
import com.qinghe.server.service.VersionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class VersionController {
    private final VersionService service;
    private final ParameterCsv csv;

    @GetMapping("/models")
    @RequireRole("ADMIN")
    public PageResult<ModelVersion> models(@RequestParam(defaultValue = "1") @Positive int page,
                                           @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.models(page, size);
    }

    @PostMapping("/models")
    @RequireRole("ADMIN")
    @ResponseStatus(HttpStatus.CREATED)
    public ModelVersion register(@RequestAttribute("currentUser") UserVO user,
                                 @RequestHeader("Idempotency-Key") String key,
                                 @Valid @RequestBody VersionRequest.Model request) {
        return service.register(user.userId(), key, request);
    }

    @GetMapping("/parameters")
    @RequireRole({"ADMIN", "FORECASTER"})
    public PageResult<ParameterVersion> parameters(@RequestParam(defaultValue = "1") @Positive int page,
                                                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.parameters(page, size);
    }

    @GetMapping("/parameters/{paramId}")
    @RequireRole({"ADMIN", "FORECASTER"})
    public ParameterVersion parameter(@PathVariable @Positive long paramId) {
        return service.parameter(paramId);
    }

    @PostMapping("/parameters")
    @RequireRole("ADMIN")
    @ResponseStatus(HttpStatus.CREATED)
    public ParameterVersion save(@RequestAttribute("currentUser") UserVO user,
                                 @RequestHeader("Idempotency-Key") String key,
                                 @Valid @RequestBody VersionRequest.Parameters request) {
        return service.save(user.userId(), key, request);
    }

    @PostMapping("/parameters/import")
    @RequireRole("ADMIN")
    @ResponseStatus(HttpStatus.CREATED)
    public ParameterVersion upload(@RequestAttribute("currentUser") UserVO user,
                                   @RequestHeader("Idempotency-Key") String key,
                                   @RequestParam @NotBlank @Size(max = 64) String versionCode,
                                   @RequestParam @NotBlank @Size(max = 512) String reason,
                                   @RequestParam MultipartFile file) throws IOException {
        var input = new VersionRequest.Parameters(versionCode, csv.parse(file.getBytes()), reason, null);
        return service.save(user.userId(), key, input);
    }

    @GetMapping("/parameters/{paramId}/export")
    @RequireRole({"ADMIN", "FORECASTER"})
    public ResponseEntity<byte[]> export(@PathVariable @Positive long paramId) throws IOException {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=params-" + paramId + ".csv")
                .body(csv.export(service.parameter(paramId).getValues()));
    }

    @GetMapping("/parameters/{paramId}/diff")
    @RequireRole({"ADMIN", "FORECASTER"})
    public List<ParameterVersion.Delta> diff(@PathVariable @Positive long paramId,
                                             @RequestParam @Positive long baseParamId) {
        return service.diff(baseParamId, service.parameter(paramId).getValues());
    }
}
