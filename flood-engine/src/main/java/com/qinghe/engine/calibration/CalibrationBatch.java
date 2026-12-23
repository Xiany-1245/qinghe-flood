package com.qinghe.engine.calibration;

import com.qinghe.engine.model.FloodModel;
import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.EventSimulation;
import com.qinghe.engine.pojo.EventSimulation.ForecastMetrics;
import com.qinghe.engine.pojo.FloodEvent;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.ModelResult;
import com.qinghe.engine.utils.BasinInfoCsvReader;
import com.qinghe.engine.utils.EventIndexCsvReader;
import com.qinghe.engine.utils.ForecastEvaluator;
import com.qinghe.engine.utils.ObservationValidator;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class CalibrationBatch {

    private final FloodModel model;
    private final BasinInfo basin;
    private final List<EventData> events;

    private record EventData(FloodEvent event, List<Observation> rows) {
    }

    // 率定时只换参数，观测数据读一次就够了
    public static CalibrationBatch load(Path directory, FloodModel model) throws IOException {
        BasinInfo basin = BasinInfoCsvReader.read(directory.resolve("basin_info.csv"));
        int step = basin.getStepHours();
        List<FloodEvent> index = EventIndexCsvReader.read(directory.resolve("events_index.csv"), step);
        List<EventData> events = new ArrayList<>();

        for (FloodEvent event : index) {
            if (!event.isCalibration()) {
                continue;
            }

            String id = event.getEventId();
            if (id.contains("/") || id.contains("\\") || id.contains(":")) {
                throw new IOException("场次编号不能包含路径：" + id);
            }
            Path file = directory.resolve("events").resolve(id + ".csv");
            List<Observation> rows = ObservationValidator.readStrict(file, step);
            if (rows.size() != event.getPeriodCount()
                    || !rows.get(0).getTime().equals(event.getStartTime())
                    || !rows.get(rows.size() - 1).getTime().equals(event.getEndTime())) {
                throw new IOException(id + " 的观测时段与场次索引不一致");
            }
            events.add(new EventData(event, rows));
        }
        if (events.isEmpty()) {
            throw new IOException("场次索引中没有率定场次");
        }
        return new CalibrationBatch(model, basin, List.copyOf(events));
    }

    int getStepHours() {
        return basin.getStepHours();
    }

    public List<EventSimulation> simulate(ModelParams params) {
        List<EventSimulation> simulations = new ArrayList<>();
        for (EventData data : events) {
            FloodEvent event = data.event();
            List<ModelResult> results = model.simulate(data.rows(), event.getInitialState(), params, basin);
            ForecastMetrics metrics = ForecastEvaluator.evaluate(data.rows(), results);
            simulations.add(new EventSimulation(event.getEventId(), results, metrics));
        }
        return List.copyOf(simulations);
    }
}
