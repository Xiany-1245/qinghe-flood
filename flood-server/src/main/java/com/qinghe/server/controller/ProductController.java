package com.qinghe.server.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.qinghe.pojo.dto.ProductQuery;
import com.qinghe.pojo.vo.ForecastDetail;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.server.annotation.RequireRole;
import com.qinghe.server.service.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/products")
public class ProductController {
    private final ProductService service;

    @GetMapping
    @RequireRole({"FORECASTER", "LEADER"})
    public PageResult<ForecastDetail> list(@Valid @ModelAttribute ProductQuery query) {
        return service.list(query);
    }

    @GetMapping("/{productNo}")
    @RequireRole({"FORECASTER", "LEADER"})
    public JsonNode detail(@PathVariable @Size(max = 64) String productNo) throws JsonProcessingException {
        return service.detail(productNo);
    }

    @GetMapping("/{productNo}/trace")
    @RequireRole({"FORECASTER", "LEADER"})
    public JsonNode trace(@PathVariable @Size(max = 64) String productNo) throws JsonProcessingException {
        return service.trace(productNo);
    }
}
