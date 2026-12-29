package com.qinghe.server.service;

import jakarta.annotation.PostConstruct;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.*;
import java.util.*;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY;

@Component
public class ParameterCsv {
    private static final List<String> HEADER = List.of("参数", "含义", "单位", "参考范围", "参数值");
    private static final CSVFormat CSV = CSVFormat.DEFAULT.builder().setHeader().get();
    private final Map<String, List<String>> template = new LinkedHashMap<>();

    @PostConstruct
    void load() throws IOException {
        try (var rows = CSV.parse(new InputStreamReader(resource("params_initial.csv"), UTF_8))) {
            for (var row : rows) template.put(row.get(0), row.toList());
        }
    }

    private InputStream resource(String name) throws IOException {
        return new ClassPathResource("qinghe/" + name).getInputStream();
    }

    public Map<String, Double> preset(String name) throws IOException {
        try (var input = resource(name)) {
            return parse(input.readAllBytes());
        }
    }

    // 按参数名读取，支持带 UTF-8 BOM 的文件。
    public Map<String, Double> parse(byte[] bytes) {
        Map<String, Double> values = new LinkedHashMap<>();
        String text = new String(bytes, UTF_8).replaceFirst("^\uFEFF", "");
        try (var rows = CSV.parse(new StringReader(text))) {
            if (!HEADER.equals(rows.getHeaderNames())) invalid("参数 CSV 表头不匹配");
            for (var row : rows) {
                String name = row.get(0).strip();
                if (!row.isConsistent() || values.containsKey(name)) invalid("参数行格式错误或重复：" + name);
                values.put(name, Double.valueOf(row.get(4)));
            }
        } catch (IOException | UncheckedIOException | NumberFormatException ex) {
            throw new ResponseStatusException(UNPROCESSABLE_ENTITY, "参数 CSV 格式或数值错误");
        }
        return values;
    }

    // 按一期参考范围和流域时段检查参数组合。
    void validate(Map<String, Double> values, int hours) {
        if (!values.keySet().equals(template.keySet())) invalid("需要完整的 16 项新安江参数");
        template.forEach((name, row) -> {
            var bounds = row.get(3).split("~");
            Double v = values.get(name);
            if (v == null || !Double.isFinite(v) || v < Double.parseDouble(bounds[0]) || v > Double.parseDouble(bounds[1])) {
                invalid(name + " 超出参考范围 " + row.get(3));
            }
        });
        if (values.get("KI") + values.get("KG") > 1) invalid("KI 与 KG 之和不能超过 1");
        double ke = values.get("KE"), x = values.get("X");
        if (ke * x > hours / 2.0 || ke * (1 - x) < hours / 2.0) invalid("KE 和 X 与时段长度不匹配");
    }

    public byte[] export(Map<String, Double> values) throws IOException {
        StringWriter output = new StringWriter();
        try (var printer = new CSVPrinter(output, CSVFormat.DEFAULT)) {
            printer.printRecord(HEADER);
            for (var row : template.values()) {
                printer.printRecord(row.get(0), row.get(1), row.get(2), row.get(3), values.get(row.get(0)));
            }
        }
        return output.toString().getBytes(UTF_8);
    }

    private static void invalid(String message) {
        throw new ResponseStatusException(UNPROCESSABLE_ENTITY, message);
    }
}
