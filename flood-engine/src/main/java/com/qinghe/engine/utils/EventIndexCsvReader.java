package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.FloodEvent;
import com.qinghe.engine.pojo.InitialState;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.DuplicateHeaderMode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class EventIndexCsvReader {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT);

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setTrim(true)
            .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
            .get();

    private EventIndexCsvReader() {
    }

    public static List<FloodEvent> read(Path file, int stepHours) throws IOException {
        if (stepHours <= 0) {
            throw new IllegalArgumentException("时段长度必须大于 0");
        }

        String csv = Files.readString(file);
        if (csv.startsWith("\uFEFF")) {
            csv = csv.substring(1);
        }

        List<FloodEvent> events = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        try (CSVParser parser = CSVParser.parse(csv, FORMAT)) {
            for (CSVRecord row : parser) {
                if (!row.isConsistent()) {
                    throw error(row, "列数与表头不一致");
                }
                FloodEvent event = readEvent(row, stepHours);
                if (!ids.add(event.getEventId())) {
                    throw error(row, "场次编号重复：" + event.getEventId());
                }
                events.add(event);
            }
            if (events.isEmpty()) {
                throw new IOException("没有洪水场次记录");
            }
            return events;
        } catch (IOException | UncheckedIOException | IllegalArgumentException e) {
            throw new IOException(file + "：" + e.getMessage(), e);
        }
    }

    private static FloodEvent readEvent(CSVRecord row, int stepHours) throws IOException {
        FloodEvent event = new FloodEvent();
        event.setEventId(required(row, "场次编号"));
        event.setPurpose(required(row, "用途"));
        if (!event.isCalibration() && !event.isValidation()) {
            throw error(row, "未知用途：" + event.getPurpose());
        }

        event.setStartTime(time(row, "起始时间"));
        event.setEndTime(time(row, "结束时间"));
        event.setPeriodCount(positiveInt(row, "时段数"));

        // 首尾时刻各有一条记录，40 条记录之间只有 39 个间隔
        Duration span = Duration.between(event.getStartTime(), event.getEndTime());
        long hours = (event.getPeriodCount() - 1L) * stepHours;
        if (span.toMinutesPart() != 0 || span.toHours() != hours) {
            throw error(row, "起止时间与时段数、时段长度不匹配");
        }

        event.setTotalRainfall(number(row, "面雨量合计(mm)"));
        event.setObservedPeak(number(row, "实测洪峰(m³/s)"));
        event.setPeakPeriod(positiveInt(row, "洪峰时段序号"));
        if (event.getPeakPeriod() > event.getPeriodCount()) {
            throw error(row, "洪峰时段序号超过时段数");
        }

        InitialState state = new InitialState();
        state.setWu(number(row, "初始WU(mm)"));
        state.setWl(number(row, "初始WL(mm)"));
        state.setWd(number(row, "初始WD(mm)"));
        state.setS(number(row, "初始S(mm)"));
        state.setQs(number(row, "初始QS(m³/s)"));
        state.setQi(number(row, "初始QI(m³/s)"));
        state.setQg(number(row, "初始QG(m³/s)"));
        event.setInitialState(state);
        return event;
    }

    private static String required(CSVRecord row, String key) throws IOException {
        if (!row.isMapped(key)) {
            throw new IOException("表头缺少列：" + key);
        }
        String value = row.get(key);
        if (value.isBlank()) {
            throw error(row, key + " 不能为空");
        }
        return value;
    }

    private static LocalDateTime time(CSVRecord row, String key) throws IOException {
        String value = required(row, key);
        try {
            return LocalDateTime.parse(value, TIME_FORMAT);
        } catch (DateTimeParseException e) {
            throw error(row, key + " 格式错误：" + value);
        }
    }

    private static int positiveInt(CSVRecord row, String key) throws IOException {
        String value = required(row, key);
        try {
            int number = Integer.parseInt(value);
            if (number <= 0) {
                throw error(row, key + " 必须大于 0");
            }
            return number;
        } catch (NumberFormatException e) {
            throw error(row, key + " 应为整数：" + value);
        }
    }

    private static double number(CSVRecord row, String key) throws IOException {
        String value = required(row, key);
        try {
            double number = Double.parseDouble(value);
            if (!Double.isFinite(number) || number < 0) {
                throw error(row, key + " 数值无效：" + value);
            }
            return number;
        } catch (NumberFormatException e) {
            throw error(row, key + " 数值格式错误：" + value);
        }
    }

    private static IOException error(CSVRecord row, String message) {
        return new IOException("第 " + (row.getRecordNumber() + 1) + " 行：" + message);
    }
}
