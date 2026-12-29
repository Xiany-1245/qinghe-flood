package com.qinghe.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.dto.ProductQuery;
import com.qinghe.pojo.vo.ForecastDetail;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.server.mapper.ProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductService {
    private final ProductMapper products;
    private final ObjectMapper json;

    public PageResult<ForecastDetail> list(ProductQuery query) {
        long offset = (long) (query.getPage() - 1) * query.getSize();
        return new PageResult<>(products.list(query, offset), query.getPage(), query.getSize(), products.count(query));
    }

    // 读取签发时保存的完整产品。
    public JsonNode detail(String number) throws JsonProcessingException {
        String content = products.content(number);
        if (content == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到已签发产品");
        }
        return json.readTree(content);
    }

    // 按产品编号追溯起报依据、来源任务和后续更正。
    public JsonNode trace(String number) throws JsonProcessingException {
        var trace = products.trace(number);
        if (trace == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到已签发产品");
        }
        var result = json.createObjectNode().put("productNo", number).put("taskId", trace.taskId())
                .put("sourceId", trace.sourceId()).put("sourceProductNo", trace.sourceProductNo())
                .put("runId", trace.runId());
        result.set("frozenAt", json.valueToTree(trace.frozenAt()));
        result.set("modelInput", json.readTree(trace.modelInput()));
        result.set("evaluation", json.readTree(trace.evaluation()));
        if (trace.metrics() != null) result.set("metrics", json.readTree(trace.metrics()));

        var source = json.readTree(trace.provenance());
        for (String field : List.of("batch", "stations", "scheme", "model", "parameterVersion",
                "qualityNotes", "correctionIds", "event")) {
            result.set(field, source.get(field));
        }
        var event = result.withObject("/event");
        for (String field : List.of("config", "initialState")) {
            if (event.path(field).isTextual()) event.set(field, json.readTree(event.get(field).asText()));
        }
        result.set("revisions", json.valueToTree(products.revisions(trace.taskId())));
        return result;
    }
}
