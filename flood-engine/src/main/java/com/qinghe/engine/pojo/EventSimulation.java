package com.qinghe.engine.pojo;

import lombok.Value;

import java.util.List;

@Value
public class EventSimulation {

    String eventId;
    List<XajResult> results;
    ForecastMetrics metrics;

    // 与场次索引一致，时段从 1 开始计数
    public int getPeakPeriod() {
        int peak = 0;
        for (int i = 1; i < results.size(); i++) {
            if (results.get(i).getSimulatedFlow() > results.get(peak).getSimulatedFlow()) {
                peak = i;
            }
        }
        return peak + 1;
    }

    public double getPeakFlow() {
        return results.get(getPeakPeriod() - 1).getSimulatedFlow();
    }
}
