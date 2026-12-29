package com.qinghe.server.controller;

import com.qinghe.pojo.vo.MessageVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.exception.ApiError;
import com.qinghe.server.service.MessageService;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/messages")
@RequiredArgsConstructor
public class MessageController {
    private final MessageService service;

    @GetMapping
    @RequireRole({"FORECASTER", "LEADER", "ADMIN"})
    public PageResult<MessageVO> list(@RequestAttribute("currentUser") UserVO user,
            @RequestParam(defaultValue = "1") @Positive int page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) int size,
            @RequestParam(required = false) Boolean unread) {
        return service.list(user.userId(), unread, page, size);
    }

    @PutMapping("/{messageId}/read")
    @RequireRole({"FORECASTER", "LEADER", "ADMIN"})
    public ResponseEntity<?> read(@RequestAttribute("currentUser") UserVO user,
            @PathVariable @Positive long messageId,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9._:-]{1,80}") String key) {
        var result = service.read(user.userId(), messageId, key);
        if (result.conflict()) return ResponseEntity.status(409).body(ApiError.of("CONFLICT", "该请求号已用于其他消息"));
        if (result.message() == null) return ResponseEntity.status(404).body(ApiError.of("NOT_FOUND", "消息不存在"));
        return ResponseEntity.ok(result.message());
    }
}
