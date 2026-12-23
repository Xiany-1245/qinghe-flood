package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.FloodEvent;
import com.qinghe.engine.pojo.InitialState;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class EventIndexCsvReader {

    private EventIndexCsvReader() {
    }

    public static List<FloodEvent> read(Path file, int stepHours) throws IOException {
        if (stepHours <= 0) {
            throw new IllegalArgumentException("时段长度必须大于 0");
        }

        List<FloodEvent> events = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        try (BufferedReader reader = Files.newBufferedReader(file);
             CSVParser parser = CsvSupport.parse(reader)) {
            for (CSVRecord row : parser) {
                CsvSupport.checkColumns(row);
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

        event.setStartTime(CsvSupport.time(row, "起始时间"));
        event.setEndTime(CsvSupport.time(row, "结束时间"));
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
        String value = CsvSupport.field(row, key);
        if (value.isBlank()) {
            throw error(row, key + " 不能为空");
        }
        return value;
    }

    private static int positiveInt(CSVRecord row, String key) throws IOException {
        return CsvSupport.positiveInt(required(row, key), CsvSupport.location(row) + key);
    }

    private static double number(CSVRecord row, String key) throws IOException {
        double value = CsvSupport.number(CsvSupport.field(row, key), CsvSupport.location(row) + key);
        if (value < 0) {
            throw error(row, key + " 不能为负数");
        }
        return value;
    }

    private static IOException error(CSVRecord row, String message) {
        return new IOException(CsvSupport.location(row) + message);
    }
}
