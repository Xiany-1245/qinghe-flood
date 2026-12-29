package com.qinghe.server.controller;

import com.qinghe.pojo.dto.Thresholds;
import com.qinghe.pojo.vo.BasinVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.BasinService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class BasinController {
    private final BasinService service;

    @GetMapping("/basins")
    @RequireRole({"FORECASTER", "LEADER", "ADMIN"})
    public List<BasinVO> list() {
        return service.list();
    }

    @GetMapping("/events")
    @RequireRole({"FORECASTER", "LEADER", "ADMIN"})
    public PageResult<BasinVO.Event> events(@RequestParam(required = false) @Positive Long basinId,
            @RequestParam(required = false) @Pattern(regexp = "CALIBRATION|VALIDATION") String purpose,
            @RequestParam(defaultValue = "1") @Positive int page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) int size) {
        return service.events(basinId, purpose, page, size);
    }

    @PutMapping("/basins/{basinId}/thresholds")
    @RequireRole("ADMIN")
    public Thresholds update(@PathVariable @Positive long basinId, @RequestAttribute("currentUser") UserVO user,
                             @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody Thresholds values) {
        return service.update(user.userId(), key, basinId, values);
    }
}
