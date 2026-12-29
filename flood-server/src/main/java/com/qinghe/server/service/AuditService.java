package com.qinghe.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.dto.AuditQuery;
import com.qinghe.pojo.vo.AuditEntry;
import com.qinghe.pojo.vo.AuditEntry.Change;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.server.mapper.AuditMapper;
import com.qinghe.server.mapper.BatchMapper;
import com.qinghe.server.utils.ObservationCsv;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import static com.qinghe.server.utils.ObservationCsv.*;

@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditMapper audits;
    private final BatchMapper batches;
    private final ObjectMapper json;

    public PageResult<AuditEntry> list(AuditQuery query) throws JsonProcessingException {
        long offset = (query.getPage() - 1L) * query.getSize();
        var items = audits.list(query, offset);
        Map<Long, Map<Long, String>> stations = new HashMap<>();
        for (var item : items) {
            var data = json.readTree(item.getRawDetail());
            item.setDetail(detail(item, data, stations));
        }
        return new PageResult<>(items, query.getPage(), query.getSize(), audits.count(query));
    }

    // 仅返回各类操作需要展示的明细。
    private Map<String, Object> detail(AuditEntry item, JsonNode data, Map<Long, Map<Long, String>> stations)
            throws JsonProcessingException {
        String action = item.getAction();
        if (action.startsWith("FORECAST_")) item.setAction(action.substring("FORECAST_".length()));
        return switch (action) {
            case "FORECAST_SUBMIT", "FORECAST_REJECT", "FORECAST_ISSUE", "WARNING_HANDLE" ->
                    Map.of("before", data.path("from").asText(), "after", data.path("to").asText());
            case "FORECAST_CREATE", "FORECAST_REPLAY", "FORECAST_COMPARE" -> Map.of("after", "QUEUED");
            case "FORECAST_FAILED" -> Map.of("before", "RUNNING", "after", "FAILED");
            case "MODEL_ATTEMPT" -> Map.of("attempt", data.path("attempt").asInt(),
                    "after", data.path("success").asBoolean() ? "SUCCEEDED" : "FAILED");
            case "CSV_IMPORT" -> Map.of("after", data.at("/batch/status").asText());
            case "BATCH_CHECK" -> Map.of("after", data.at("/result/status").asText());
            case "BATCH_CORRECT" -> Map.of("fields", corrections(data, stations),
                    "after", data.at("/result/status").asText());
            case "USER_CREATE" -> Map.of("after", json.readTree(data.get("resultJson").asText()).path("role").asText());
            case "USER_UPDATE", "BASIN_THRESHOLDS" -> {
                var before = data.path("before");
                var after = json.readTree(data.get("resultJson").asText());
                List<Change> fields = new ArrayList<>();
                for (String key : List.of("displayName", "role", "enabled", "warnQ", "guaranteeQ")) {
                    if (!before.path(key).equals(after.path(key))) {
                        fields.add(new Change(key, before.path(key).asText(), after.path(key).asText()));
                    }
                }
                yield Map.of("fields", fields);
            }
            case "JOB_CREATE", "JOB_UPDATE" -> {
                var job = json.readTree(data.get("resultJson").asText());
                yield Map.of("after", job.path("enabled").asBoolean() ? "ENABLED" : "DISABLED");
            }
            case "SCHEME_TRANSITION" -> {
                item.setAction("SCHEME_" + json.readTree(data.get("requestJson").asText()).path("action").asText());
                yield Map.of("after", json.readTree(data.get("resultJson").asText()).path("status").asText());
            }
            case "PARAM_CREATE" -> {
                var changes = json.readTree(data.get("requestJson").asText()).path("changes");
                List<Change> fields = new ArrayList<>();
                for (var change : changes) {
                    fields.add(new Change(change.path("name").asText(), change.path("before").asText(),
                            change.path("after").asText()));
                }
                yield Map.of("fields", fields);
            }
            default -> Map.of();
        };
    }

    // 按原始行号和列名配对修正前后的观测值。
    private List<Change> corrections(JsonNode data, Map<Long, Map<Long, String>> stations) {
        List<Change> fields = new ArrayList<>();
        for (var change : data.at("/request/changes")) {
            String field = change.path("field").asText();
            String column = switch (field) {
                case "TIME" -> TIME;
                case "P" -> P;
                case "EM" -> EM;
                case "Q" -> Q;
                case "STATION_RAIN" -> stations.computeIfAbsent(data.at("/result/eventId").asLong(), this::columns)
                        .get(change.path("stationId").asLong());
                default -> field;
            };
            String name = change.path("lineNo").asText() + ":" + column;
            String before = data.path("before").path(name).asText();
            String after = change.path("TIME".equals(field) ? "time" : "value").asText();
            fields.add(new Change(name, before.isBlank() ? "缺测" : before, after));
        }
        return fields;
    }

    private Map<Long, String> columns(long eventId) {
        Map<Long, String> columns = new HashMap<>();
        batches.stations(eventId).forEach(s -> columns.put(s.id(), ObservationCsv.column(s)));
        return columns;
    }
}
