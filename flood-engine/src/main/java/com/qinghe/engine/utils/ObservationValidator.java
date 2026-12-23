package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.FloodEvent;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.QualityReport;
import com.qinghe.engine.pojo.QualityReport.QualityIssue;
import com.qinghe.engine.utils.ObservationCsvReader.ObservationField;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class ObservationValidator {

    private ObservationValidator() {
    }

    public static QualityReport check(Path file, int stepHours) throws IOException {
        return validate(ObservationCsvReader.readRaw(file), stepHours);
    }

    // 严格模式下，所有问题一起抛出
    public static List<Observation> readStrict(Path file, int stepHours) throws IOException {
        return check(file, stepHours).requireValid();
    }

    public static List<Observation> readEvent(Path directory, FloodEvent event, int step) throws IOException {
        String id = event.getEventId();
        if (id.contains("/") || id.contains("\\") || id.contains(":")) {
            throw new IOException("场次编号不能包含路径：" + id);
        }
        Path file = directory.resolve("events").resolve(id + ".csv");
        List<Observation> rows = ObservationValidator.readStrict(file, step);
        if (rows.size() != event.getPeriodCount()
                || !rows.get(0).getTime().equals(event.getStartTime())
                || !rows.get(rows.size() - 1).getTime().equals(event.getEndTime())) {
            throw new IOException(id + " 的观测时段与场次索引不一致");
        }
        return rows;
    }

    public static QualityReport validate(List<Observation> rows, int stepHours) {
        if (stepHours <= 0) {
            throw new IllegalArgumentException("时段长度必须大于 0 小时");
        }
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("没有观测记录");
        }

        List<QualityIssue> issues = new ArrayList<>();
        LocalDateTime previous = null;
        int line = 1; // 第一行是表头
        for (Observation row : rows) {
            line++;
            if (row == null || row.getTime() == null) {
                throw new IllegalArgumentException("第 " + line + " 行缺少观测时间");
            }
            LocalDateTime time = row.getTime();
            for (ObservationField field : ObservationField.values()) {
                Double value = field.get(row);
                String column = field.getColumn();
                if (value == null) {
                    issues.add(new QualityIssue("缺测", line, time, column, "空值"));
                } else if (value == ObservationCsvReader.MISSING_VALUE) {
                    issues.add(new QualityIssue("缺测", line, time, column, "缺测标记 " + value));
                } else if (!Double.isFinite(value)) {
                    throw new IllegalArgumentException("第 " + line + " 行 " + column + " 不是有限数");
                } else if (value < 0) {
                    issues.add(new QualityIssue("负值", line, time, column, value.toString()));
                }
            }
            if (previous != null) {
                checkTime(previous, time, line, stepHours, issues);
            }
            previous = time;
        }
        return new QualityReport(List.copyOf(rows), List.copyOf(issues));
    }

    private static void checkTime(LocalDateTime previous, LocalDateTime time, int line,
                                  int stepHours, List<QualityIssue> issues) {
        Duration gap = Duration.between(previous, time);
        if (gap.isZero() || gap.isNegative()) {
            String reason = gap.isZero() ? "时间回退或重复：与上一行相同" : "时间回退：早于上一行";
            issues.add(new QualityIssue("乱序", line, time, "时间", reason));
        } else if (!gap.equals(Duration.ofHours(stepHours))) {
            String actual = gap.toHours() + " 小时";
            if (gap.toMinutesPart() != 0) {
                actual = gap.toMinutes() + " 分钟";
            }
            if (gap.toSecondsPart() != 0 || gap.getNano() != 0) {
                actual = gap.toString();
            }
            issues.add(new QualityIssue("乱序", line, time, "时间",
                    "与上一行间隔 " + actual + "，应为 " + stepHours + " 小时"));
        }
    }
}
