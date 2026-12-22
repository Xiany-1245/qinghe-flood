package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.BasinInfo;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.DuplicateHeaderMode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BasinInfoCsvReader {

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setTrim(true)
            .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
            .get();

    // 例如：青岭0.22
    private static final Pattern STATION = Pattern.compile("([\\p{L}]+)\\s*(\\d+(?:\\.\\d+)?)");
    private static final Pattern YEAR = Pattern.compile("(\\d{4})(?:年(?:（虚拟）|\\(虚拟\\))?)?");
    private static final double EPS = 1e-9;

    private BasinInfoCsvReader() {
    }

    public static BasinInfo read(Path file) throws IOException {
        try {
            Map<String, String> items = readItems(file);
            BasinInfo basin = new BasinInfo();
            basin.setBasinName(required(items, "流域名称"));
            basin.setArea(positiveNumber(items, "流域面积 F"));
            basin.setOutlet(required(items, "出口断面"));
            basin.setReservoir(required(items, "水库"));
            basin.setStepHours(positiveInteger(items, "数据时段长 Δt"));
            basin.setFlowCoefficient(positiveNumber(items, "流量换算系数 U=F/(3.6Δt)"));
            basin.setStationCount(positiveInteger(items, "雨量站数量"));
            basin.setStationWeights(parseWeights(required(items, "泰森权重")));
            basin.setEvaporationRatios(parseRatios(required(items, "蒸散发日内分配")));
            basin.setYear(parseYear(required(items, "数据年份")));
            basin.setRoutingMethod(required(items, "汇流方式"));

            if (basin.getStationWeights().size() != basin.getStationCount()) {
                throw new IOException("泰森权重中的站数与雨量站数量不一致");
            }
            if (basin.getEvaporationRatios().size() * (long) basin.getStepHours() != 24) {
                throw new IOException("蒸散发日内分配的时段数与数据时段长不匹配");
            }
            return basin;
        } catch (IOException | UncheckedIOException | IllegalArgumentException e) {
            throw new IOException(file + "：" + e.getMessage(), e);
        }
    }

    private static Map<String, String> readItems(Path file) throws IOException {
        String csv = Files.readString(file);
        if (csv.startsWith("\uFEFF")) {
            csv = csv.substring(1);
        }

        // 每行存一个属性，按项目名取值，行的顺序可以变
        Map<String, String> items = new LinkedHashMap<>();
        try (CSVParser parser = CSVParser.parse(csv, FORMAT)) {
            if (!parser.getHeaderNames().containsAll(List.of("项目", "取值"))) {
                throw new IOException("表头缺少“项目”或“取值”列");
            }
            for (CSVRecord row : parser) {
                if (!row.isConsistent()) {
                    throw new IOException("第 " + (row.getRecordNumber() + 1) + " 行列数与表头不一致");
                }
                String key = row.get("项目");
                if (key.isBlank()) {
                    throw new IOException("第 " + (row.getRecordNumber() + 1) + " 行项目名为空");
                }
                if (items.putIfAbsent(key, row.get("取值")) != null) {
                    throw new IOException("项目重复：" + key);
                }
            }
        }
        return items;
    }

    private static String required(Map<String, String> items, String key) throws IOException {
        String value = items.get(key);
        if (value == null || value.isBlank()) {
            throw new IOException("缺少取值：" + key);
        }
        return value;
    }

    private static int positiveInteger(Map<String, String> items, String key) throws IOException {
        String value = required(items, key);
        try {
            int number = Integer.parseInt(value);
            if (number <= 0) {
                throw new IOException(key + " 必须大于 0");
            }
            return number;
        } catch (NumberFormatException e) {
            throw new IOException(key + " 应为整数：" + value, e);
        }
    }

    private static double positiveNumber(Map<String, String> items, String key) throws IOException {
        double number = parseNumber(required(items, key), key);
        if (number <= 0) {
            throw new IOException(key + " 必须大于 0");
        }
        return number;
    }

    private static double parseNumber(String text, String key) throws IOException {
        try {
            double number = Double.parseDouble(text);
            if (!Double.isFinite(number)) {
                throw new IOException(key + " 不是有限数：" + text);
            }
            return number;
        } catch (NumberFormatException e) {
            throw new IOException(key + " 数值格式错误：" + text, e);
        }
    }

    private static int parseYear(String text) throws IOException {
        Matcher matcher = YEAR.matcher(text);
        if (!matcher.matches()) {
            throw new IOException("数据年份格式错误：" + text);
        }
        return Integer.parseInt(matcher.group(1));
    }

    private static Map<String, Double> parseWeights(String text) throws IOException {
        Map<String, Double> weights = new LinkedHashMap<>();
        for (String item : text.split("[,，]", -1)) {
            Matcher matcher = STATION.matcher(item.trim());
            if (!matcher.matches()) {
                throw new IOException("泰森权重格式错误：" + item);
            }
            String name = matcher.group(1);
            double weight = parseNumber(matcher.group(2), "泰森权重");
            if (weights.putIfAbsent(name, weight) != null) {
                throw new IOException("雨量站重复：" + name);
            }
        }
        checkRatios(weights.values(), "泰森权重");
        return weights;
    }

    private static List<Double> parseRatios(String text) throws IOException {
        List<Double> ratios = new ArrayList<>();
        for (String item : text.split("[,，]", -1)) {
            ratios.add(parseNumber(item.trim(), "蒸散发日内分配"));
        }
        checkRatios(ratios, "蒸散发日内分配");
        return ratios;
    }

    private static void checkRatios(Collection<Double> ratios, String name) throws IOException {
        double sum = 0;
        for (double ratio : ratios) {
            if (ratio < 0 || ratio > 1) {
                throw new IOException(name + " 中的比例超出 0 到 1 的范围：" + ratio);
            }
            sum += ratio;
        }
        if (Math.abs(sum - 1) > EPS) {
            throw new IOException(name + " 合计应为 1，实际为 " + sum);
        }
    }
}
