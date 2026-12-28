package com.qinghe.server.utils;

import com.qinghe.pojo.entity.FloodEvent;
import com.qinghe.pojo.entity.Station;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.*;

public final class ObservationCsv {
    public static final String TIME = "时间";
    public static final String P = "面雨量P(mm)";
    public static final String EM = "蒸发皿EM(mm)";
    public static final String Q = "实测流量Q(m3/s)";
    public static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final CSVFormat CSV = CSVFormat.RFC4180.builder().setHeader().get();

    public record Reading(long stationId, Double rain) {}
    public record Row(int line, LocalDateTime time, Double rain, Double em, Double q,
               List<Reading> readings, Map<String, String> raw) {}
    public record Issue(Integer line, LocalDateTime time, String field, String raw, String kind, boolean blocking) {
        public String key() {
            String position = time == null ? "line-" + line : time.toString();
            return position + ":" + field + ":" + kind;
        }
    }
    public record Result(List<Row> rows, List<Issue> issues) {
        public String status() {
            if (rows.isEmpty()) return "REJECTED";
            if (issues.stream().anyMatch(Issue::blocking)) return "BLOCKED";
            return issues.isEmpty() ? "READY" : "DEGRADED";
        }
    }

    public static String column(Station station) {
        return "P_" + station.name() + "(mm)";
    }

    private static Result reject(Integer line, String field, String detail) {
        return new Result(List.of(), List.of(new Issue(line, null, field, detail, "FORMAT", true)));
    }

    public static Result parse(byte[] bytes, FloodEvent event, List<Station> stations) {
        Set<String> required = new LinkedHashSet<>(List.of(TIME, P, EM, Q));
        stations.forEach(s -> required.add(column(s)));
        if (stations.size() != 6 || required.size() != 10 ||
                !event.start().plusHours((event.periods() - 1L) * event.stepHours()).equals(event.end())) {
            throw new IllegalStateException("请检查场次时间轴和六个雨量站配置");
        }
        List<Row> rows = new ArrayList<>();
        List<Issue> issues = new ArrayList<>();
        int line = 1;
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            try (CSVParser parser = CSVParser.parse(text, CSV)) {
                var header = parser.getHeaderNames();
                for (String field : required) {
                    if (!header.contains(field)) return reject(null, field, "第 1 行缺列");
                }
                if (new HashSet<>(header).size() != header.size()) return reject(null, "CSV", "第 1 行列名重复");
                line = 2;
                for (var record : parser) {
                    if (!record.isConsistent() || parser.getCurrentLineNumber() != line) {
                        return reject(line, "CSV", "列数不符或记录跨行");
                    }
                    for (String cell : record) {
                        if (cell.length() > 8192) return reject(line, "CSV", "字段过长");
                    }
                    rows.add(checkRow(record.toMap(), line, event, stations, issues));
                    line++;
                }
            }
        } catch (IOException | UncheckedIOException | IllegalArgumentException ex) {
            return reject(line == 1 ? null : line, "CSV", "UTF-8 编码或 CSV 结构错误");
        }
        if (rows.isEmpty()) return reject(null, "CSV", "没有观测数据");
        return summarize(event, rows, issues);
    }

    public static Result recheck(Map<Integer, Map<String, String>> data, FloodEvent event, List<Station> stations) {
        List<Row> rows = new ArrayList<>();
        List<Issue> issues = new ArrayList<>();
        data.forEach((line, values) -> rows.add(checkRow(values, line, event, stations, issues)));
        return summarize(event, rows, issues);
    }

    private static Result summarize(FloodEvent event, List<Row> rows, List<Issue> issues) {
        if (rows.size() != event.periods()) {
            issues.add(new Issue(null, null, "periodCount", String.valueOf(rows.size()), "TIME", true));
        }
        return new Result(rows, issues);
    }

    private static Row checkRow(Map<String, String> raw, int line, FloodEvent event,
                                List<Station> stations, List<Issue> issues) {
        LocalDateTime time = null;
        try {
            var parsed = LocalDateTime.parse(raw.get(TIME).strip(), FORMAT);
            if (parsed.getYear() >= 1000 && parsed.getYear() <= 9999) time = parsed;
        } catch (DateTimeParseException ignored) {
            // 无法解析的时间保留原文，供人工修正。
        }
        var expected = event.start().plusHours((line - 2L) * event.stepHours());
        if (!expected.equals(time) || expected.isAfter(event.end())) {
            issues.add(new Issue(line, time, "time", raw.get(TIME), "TIME", true));
        }

        List<Reading> readings = new ArrayList<>();
        BigDecimal weights = BigDecimal.ZERO;
        double weighted = 0;
        for (Station station : stations) {
            Double rain = value(raw.get(column(station)), station.code(), line, time, false, issues);
            readings.add(new Reading(station.id(), rain));
            if (rain != null) {
                weights = weights.add(station.weight());
                weighted += rain * station.weight().doubleValue();
            }
        }
        boolean canRecover = weights.compareTo(BigDecimal.ONE) == 0 && Double.isFinite(weighted)
                && readings.stream().allMatch(r -> r.rain() != null);
        Double p = value(raw.get(P), "P", line, time, !canRecover, issues);
        if (p == null && canRecover) p = weighted;
        Double em = value(raw.get(EM), "EM", line, time, true, issues);
        Double q = value(raw.get(Q), "Q", line, time, false, issues);
        return new Row(line, time, p, em, q, readings, raw);
    }

    private static Double value(String raw, String field, int line, LocalDateTime time,
                                boolean blocking, List<Issue> issues) {
        String text = raw.strip();
        String kind;
        if (text.isEmpty()) {
            kind = "MISSING";
        } else {
            try {
                double v = new BigDecimal(text).doubleValue();
                if (Double.isFinite(v) && v >= 0) return v;
                kind = !Double.isFinite(v) ? "FORMAT" : v == -999 ? "MISSING" : "NEGATIVE";
            } catch (NumberFormatException ex) {
                kind = "FORMAT";
            }
        }
        issues.add(new Issue(line, time, field, raw, kind, blocking));
        return null;
    }
}
