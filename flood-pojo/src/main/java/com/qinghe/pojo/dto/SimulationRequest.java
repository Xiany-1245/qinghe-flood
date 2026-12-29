package com.qinghe.pojo.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record SimulationRequest(String modelVersion, Basin basin, Map<String, Double> parameters,
                                Map<String, Double> initialState, List<WeatherPoint> observations) {
    public record Basin(double areaKm2, int stepHours) {}

    // 模型只接收面雨量和蒸发量，实测流量留在业务服务做评价。
    public record WeatherPoint(OffsetDateTime time, double rainMm, double emMm) {}
}
