package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.ModelParams;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.DuplicateHeaderMode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ModelParamsCsvReader {

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setTrim(true)
            .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
            .get();

    private ModelParamsCsvReader() {
    }

    public static ModelParams read(Path file) throws IOException {
        Map<String, Double> values = new LinkedHashMap<>();
        readRanges(file).forEach((name, range) -> values.put(name, range.initial()));
        return toParams(values);
    }

    public record ParameterRange(double min, double max, double initial, String meaning, String unit) {
    }

    public static Map<String, ParameterRange> readRanges(Path file) throws IOException {
        String csv = Files.readString(file);
        if (csv.startsWith("\uFEFF")) {
            csv = csv.substring(1);
        }

        try (CSVParser parser = CSVParser.parse(csv, FORMAT)) {
            for (String column : List.of("参数", "参考范围", "参数值")) {
                if (!parser.getHeaderNames().contains(column)) {
                    throw new IOException("表头缺少列：" + column);
                }
            }

            Map<String, ParameterRange> ranges = new LinkedHashMap<>();
            for (CSVRecord row : parser) {
                long line = row.getRecordNumber() + 1;
                if (!row.isConsistent()) {
                    throw new IOException("第 " + line + " 行列数与表头不一致");
                }
                String name = row.get("参数");
                if (name.isBlank()) {
                    throw new IOException("第 " + line + " 行参数名为空");
                }
                if (ranges.containsKey(name)) {
                    throw new IOException("第 " + line + " 行参数重复：" + name);
                }
                ranges.put(name, readRange(row, name));
            }
            return Collections.unmodifiableMap(ranges);
        } catch (IOException | UncheckedIOException | IllegalArgumentException e) {
            throw new IOException(file + "：" + e.getMessage(), e);
        }
    }

    private static ParameterRange readRange(CSVRecord row, String name) throws IOException {
        String range = row.get("参考范围");
        String[] bounds = range.split("[~～]", -1);
        if (bounds.length != 2) {
            throw new IOException(name + " 参考范围格式错误：" + range);
        }
        double min = number(bounds[0], name + " 参考范围下限");
        double max = number(bounds[1], name + " 参考范围上限");
        if (min > max) {
            throw new IOException(name + " 参考范围下限大于上限：" + range);
        }

        double value = number(row.get("参数值"), name + " 参数值");
        if (value < min || value > max) {
            throw new IOException(name + " 初值 " + value + " 超出参考范围 " + range);
        }
        return new ParameterRange(min, max, value, row.isMapped("含义") ? row.get("含义") : "",
                row.isMapped("单位") ? row.get("单位") : "");
    }

    private static double number(String text, String field) throws IOException {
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

    public static ModelParams toParams(Map<String, Double> source) throws IOException {
        Map<String, Double> values = new LinkedHashMap<>(source);
        ModelParams params = new ModelParams();
        params.setK(take(values, "K"));
        params.setWum(take(values, "WUM"));
        params.setWlm(take(values, "WLM"));
        params.setWdm(take(values, "WDM"));
        params.setC(take(values, "C"));
        params.setB(take(values, "B"));
        params.setIm(take(values, "IM"));
        params.setSm(take(values, "SM"));
        params.setEx(take(values, "EX"));
        params.setKi(take(values, "KI"));
        params.setKg(take(values, "KG"));
        params.setCs(take(values, "CS"));
        params.setCi(take(values, "CI"));
        params.setCg(take(values, "CG"));
        params.setKe(take(values, "KE"));
        params.setX(take(values, "X"));

        // 取完后剩下的就是表里多出来的参数
        if (!values.isEmpty()) {
            throw new IOException("未知参数：" + values.keySet());
        }
        return params;
    }

    private static double take(Map<String, Double> values, String name) throws IOException {
        Double value = values.remove(name);
        if (value == null) {
            throw new IOException("缺少参数：" + name);
        }
        return value;
    }
}
