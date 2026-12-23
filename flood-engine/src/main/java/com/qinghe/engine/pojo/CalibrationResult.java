package com.qinghe.engine.pojo;

import lombok.Value;

import java.util.List;
import java.util.Map;

@Value
public class CalibrationResult {

    Map<String, Double> values;
    List<EventSimulation> before;
    List<EventSimulation> after;

    public static double meanDc(List<EventSimulation> events) {
        double sum = 0;
        for (EventSimulation event : events) {
            Double dc = event.getMetrics().getDc();
            if (dc == null || !Double.isFinite(dc)) {
                throw new IllegalArgumentException(event.getEventId() + " 的 DC 无法用于率定");
            }
            sum += dc;
        }
        return sum / events.size();
    }
}
