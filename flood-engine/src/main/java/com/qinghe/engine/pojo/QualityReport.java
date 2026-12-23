package com.qinghe.engine.pojo;

import lombok.Value;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

@Value
public class QualityReport {
    List<Observation> observations;
    List<QualityIssue> issues;

    public boolean isValid() {
        return issues.isEmpty();
    }

    public List<Observation> requireValid() {
        if (!isValid()) {
            String details = issues.stream().map(QualityIssue::toString).collect(Collectors.joining("\n"));
            throw new IllegalArgumentException("数据校验未通过，共 " + issues.size() + " 处问题：\n" + details);
        }
        return observations;
    }

    @Value
    public static class QualityIssue {

        private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm");

        String type;
        int line; // CSV 行号，含表头
        LocalDateTime time;
        String column;
        String reason;

        @Override
        public String toString() {
            return type + " | 第" + line + "行(" + time.format(FORMAT) + ") | " + column + "：" + reason;
        }
    }
}
