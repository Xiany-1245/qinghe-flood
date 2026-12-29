package com.qinghe.server.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.vo.DailyReportVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.server.mapper.ReportMapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.LivenessState;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class MonitorService {
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private final HealthEndpoint health;
    private final ApplicationAvailability availability;
    private final ReportMapper reports;
    private final ObjectMapper json;

    public Map<String, String> services() {
        String server = availability.getLivenessState() == LivenessState.CORRECT ? status("diskSpace") : "DOWN";
        return Map.of("server", server, "model", status("model"), "mysql", status("db"));
    }

    private String status(String name) {
        var component = health.healthForPath(name);
        return component == null ? "UNKNOWN" : component.getStatus().getCode();
    }

    // 面板与日报使用相同的统计口径。
    public Map<String, Object> monitor(OffsetDateTime from, OffsetDateTime to) {
        var stats = reports.statistics(from.atZoneSameInstant(ZONE).toLocalDateTime(),
                to.atZoneSameInstant(ZONE).toLocalDateTime());
        return Map.of("fromTime", from, "toTime", to, "services", services(), "statistics", stats);
    }

    public LocalDate generate(long runId, Map<String, String> services) {
        var end = LocalDateTime.now(ZONE).truncatedTo(ChronoUnit.MILLIS);
        var start = end.toLocalDate().atStartOfDay();
        var metrics = Map.of("services", services, "statistics", reports.statistics(start, end));
        reports.save(runId, start, end, json.valueToTree(metrics).toString());
        return start.toLocalDate();
    }

    public PageResult<DailyReportVO> list(LocalDate date, int page, int size) {
        return new PageResult<>(reports.list(date, (page - 1L) * size, size), page, size, reports.count(date));
    }

    private static final List<String> COLUMNS = List.of("expected", "received", "arrivalRate",
            "expectedFields", "missingFields", "missingRate", "issueCount", "started", "finished",
            "successful", "successRate", "avgDurationMs", "alertCount", "guaranteeCount", "handledCount",
            "failedRuns", "observedSeconds", "downtimeSeconds", "availability");

    // 按执行编号导出当次保存的状态和统计值，缺失指标留空。
    public byte[] export(long runId) throws IOException {
        var report = reports.find(runId);
        if (report == null) return null;
        var services = json.readTree(report.services());
        var stats = json.readTree(report.statistics());
        var output = new StringWriter();
        try (var csv = new CSVPrinter(output, CSVFormat.DEFAULT)) {
            var header = new ArrayList<>(List.of("runId", "reportDate", "windowStart", "windowEnd",
                    "server", "model", "mysql"));
            header.addAll(COLUMNS);
            csv.printRecord(header);
            var time = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
            csv.print(report.runId());
            csv.print(report.reportDate());
            csv.print(time.format(report.windowStart()));
            csv.print(time.format(report.windowEnd()));
            for (String key : List.of("server", "model", "mysql")) csv.print(services.path(key).asText(""));
            for (String key : COLUMNS) csv.print(stats.path(key).asText(""));
            csv.println();
        }
        return output.toString().getBytes(StandardCharsets.UTF_8);
    }
}
