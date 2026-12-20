package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.Observation;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.DuplicateHeaderMode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;

public final class ObservationCsvReader {

    static final double MISSING_VALUE = -999.0;
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT);

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setTrim(true)
            .setIgnoreEmptyLines(false)
            .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
            .get();

    private ObservationCsvReader() {
    }

    // 空白和 -999 都按 null 处理
    public static List<Observation> read(Path file) throws IOException {
        List<Observation> observations = readRaw(file);
        for (Observation row : observations) {
            for (ObservationField field : ObservationField.values()) {
                Double value = field.get(row);
                if (value != null && value == MISSING_VALUE) {
                    field.set(row, null);
                }
            }
        }
        return observations;
    }

    // 质检时保留 -999，和空白区分开
    static List<Observation> readRaw(Path file) throws IOException {
        List<Observation> observations = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            // 跳过 BOM，防止首列“时间”匹配不上
            reader.mark(1);
            if (reader.read() != '\uFEFF') {
                reader.reset();
            }

            try (CSVParser parser = FORMAT.parse(reader)) {
                for (CSVRecord row : parser) {
                    if (!row.isConsistent()) {
                        throw new IOException("第 " + (row.getRecordNumber() + 1) + " 行的列数与表头不一致");
                    }
                    observations.add(toObservation(row));
                }
            }
            if (observations.isEmpty()) {
                throw new IOException("文件中没有观测记录");
            }
        } catch (UncheckedIOException e) {
            throw new IOException(file + " 读取失败：" + e.getMessage(), e.getCause());
        } catch (IOException | IllegalArgumentException e) {
            throw new IOException(file + "：" + e.getMessage(), e);
        }
        return observations;
    }

    private static Observation toObservation(CSVRecord row) throws IOException {
        Observation observation = new Observation();
        String time = field(row, "时间");
        try {
            observation.setTime(LocalDateTime.parse(time, TIME_FORMAT));
        } catch (DateTimeParseException e) {
            throw new IOException("第 " + (row.getRecordNumber() + 1) + " 行时间格式错误：" + time, e);
        }

        for (ObservationField field : ObservationField.values()) {
            field.set(observation, number(row, field.getColumn()));
        }
        return observation;
    }

    private static String field(CSVRecord row, String column) throws IOException {
        if (!row.isMapped(column)) {
            throw new IOException("缺少必需列 " + column);
        }
        return row.get(column);
    }

    private static Double number(CSVRecord row, String column) throws IOException {
        String text = field(row, column);
        if (text.isBlank()) {
            return null;
        }
        double value;
        try {
            value = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            throw new IOException("第 " + (row.getRecordNumber() + 1) + " 行 " + column + " 不是数字：" + text, e);
        }
        if (!Double.isFinite(value)) {
            throw new IOException("第 " + (row.getRecordNumber() + 1) + " 行 " + column + " 不是有限数：" + text);
        }
        return value;
    }
}
