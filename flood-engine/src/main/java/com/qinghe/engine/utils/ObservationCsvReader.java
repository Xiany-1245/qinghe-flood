package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.Observation;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

public final class ObservationCsvReader {

    static final double MISSING_VALUE = -999.0;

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
        try (BufferedReader reader = Files.newBufferedReader(file);
             CSVParser parser = CsvSupport.parseObservations(reader)) {
            for (CSVRecord row : parser) {
                CsvSupport.checkColumns(row);
                observations.add(toObservation(row));
            }
            if (observations.isEmpty()) {
                throw new IOException("文件中没有观测记录");
            }
            return observations;
        } catch (IOException | UncheckedIOException | IllegalArgumentException e) {
            throw new IOException(file + "：" + e.getMessage(), e);
        }
    }

    private static Observation toObservation(CSVRecord row) throws IOException {
        Observation observation = new Observation();
        observation.setTime(CsvSupport.time(row, "时间"));
        for (ObservationField field : ObservationField.values()) {
            String column = field.getColumn();
            String text = CsvSupport.field(row, column);
            if (!text.isBlank()) {
                field.set(observation, CsvSupport.number(text, CsvSupport.location(row) + column));
            }
        }
        return observation;
    }

    @RequiredArgsConstructor
    enum ObservationField {
        QINGLING("P_青岭(mm)", Observation::getQingling, Observation::setQingling),
        SHILIN("P_石林(mm)", Observation::getShilin, Observation::setShilin),
        XIKOU("P_溪口(mm)", Observation::getXikou, Observation::setXikou),
        LONGTAN("P_龙潭(mm)", Observation::getLongtan, Observation::setLongtan),
        BAISHA("P_白沙(mm)", Observation::getBaisha, Observation::setBaisha),
        MEIXI("P_梅溪(mm)", Observation::getMeixi, Observation::setMeixi),
        RAINFALL("面雨量P(mm)", Observation::getRainfall, Observation::setRainfall),
        EVAPORATION("蒸发皿EM(mm)", Observation::getEvaporation, Observation::setEvaporation),
        FLOW("实测流量Q(m3/s)", Observation::getObservedFlow, Observation::setObservedFlow);

        @Getter
        private final String column;
        private final Function<Observation, Double> getter;
        private final BiConsumer<Observation, Double> setter;

        Double get(Observation row) {
            return getter.apply(row);
        }

        void set(Observation row, Double value) {
            setter.accept(row, value);
        }
    }
}
