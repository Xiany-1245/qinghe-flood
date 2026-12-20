package com.qinghe.engine.pojo;

import lombok.Value;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Value
public class QualityIssue {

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
