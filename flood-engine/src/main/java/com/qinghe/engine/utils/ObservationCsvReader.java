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

/** 读取一场洪水的观测记录，保留原始顺序，供后续数据质检使用。 */
public final class ObservationCsvReader {

    private static final double MISSING_VALUE = -999.0;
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

    /** 按表头读取 UTF-8 文件。数值缺测时返回 null，文件结构或字段格式错误时抛出 IOException。 */
    public static List<Observation> read(Path file) throws IOException {
        List<Observation> observations = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            // 部分 CSV 带有 BOM，直接解析会导致首列的名称多出一个字符。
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

        observation.setQingling(number(row, "P_青岭(mm)"));
        observation.setShilin(number(row, "P_石林(mm)"));
        observation.setXikou(number(row, "P_溪口(mm)"));
        observation.setLongtan(number(row, "P_龙潭(mm)"));
        observation.setBaisha(number(row, "P_白沙(mm)"));
        observation.setMeixi(number(row, "P_梅溪(mm)"));
        observation.setRainfall(number(row, "面雨量P(mm)"));
        observation.setEvaporation(number(row, "蒸发皿EM(mm)"));
        observation.setObservedFlow(number(row, "实测流量Q(m3/s)"));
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
        return value == MISSING_VALUE ? null : value;
    }
}
