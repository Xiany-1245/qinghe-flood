package com.qinghe.server.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.qinghe.pojo.dto.AuditQuery;
import com.qinghe.pojo.vo.AuditEntry;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.AuditService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/audits")
public class AuditController {
    private final AuditService service;

    @GetMapping
    @RequireRole({"LEADER", "ADMIN"})
    public PageResult<AuditEntry> list(@Valid @ModelAttribute AuditQuery query) throws JsonProcessingException {
        return service.list(query);
    }
}
