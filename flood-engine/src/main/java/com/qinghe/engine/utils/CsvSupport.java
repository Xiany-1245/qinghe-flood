package com.qinghe.engine.utils;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.DuplicateHeaderMode;

import java.io.BufferedReader;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

final class CsvSupport {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT);

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setTrim(true)
            .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
            .get();

    private static final CSVFormat OBSERVATIONS = FORMAT.builder().setIgnoreEmptyLines(false).get();

    private CsvSupport() {
    }

    static CSVParser parse(BufferedReader reader) throws IOException {
        return parse(reader, FORMAT);
    }

    static CSVParser parseObservations(BufferedReader reader) throws IOException {
        return parse(reader, OBSERVATIONS);
    }

    private static CSVParser parse(BufferedReader reader, CSVFormat format) throws IOException {
        // 跳过 Excel 导出的 UTF-8 BOM
        reader.mark(1);
        if (reader.read() != '\uFEFF') {
            reader.reset();
        }
        return format.parse(reader);
    }

    static void checkColumns(CSVRecord row) throws IOException {
        if (!row.isConsistent()) {
            throw new IOException(location(row) + "列数与表头不一致");
        }
    }

    static String location(CSVRecord row) {
        return "第 " + (row.getRecordNumber() + 1) + " 行 ";
    }

    static String field(CSVRecord row, String key) throws IOException {
        if (!row.isMapped(key)) {
            throw new IOException("表头缺少列：" + key);
        }
        return row.get(key);
    }

    static LocalDateTime time(CSVRecord row, String key) throws IOException {
        String text = field(row, key);
        try {
            return LocalDateTime.parse(text, TIME_FORMAT);
        } catch (DateTimeParseException e) {
            throw new IOException(location(row) + key + "格式错误：" + text, e);
        }
    }

    static int positiveInt(String text, String field) throws IOException {
        try {
            int value = Integer.parseInt(text);
            if (value <= 0) {
                throw new IOException(field + " 必须大于 0");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new IOException(field + " 应为整数：" + text, e);
        }
    }

    static double number(String text, String field) throws IOException {
        if (text.isBlank()) {
            throw new IOException(field + "不能为空");
        }
        try {
            double value = Double.parseDouble(text);
            if (!Double.isFinite(value)) {
                throw new IOException(field + "不是有限数：" + text);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new IOException(field + "格式错误：" + text, e);
        }
    }
}
