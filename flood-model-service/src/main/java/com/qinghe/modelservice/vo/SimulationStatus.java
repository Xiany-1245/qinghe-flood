package com.qinghe.modelservice.vo;

import java.time.OffsetDateTime;
import java.util.List;

public record SimulationStatus(long simulationId, String status, String modelVersion,
                               List<Point> points, ApiError error) {
    public record Point(OffsetDateTime time, double simulatedQ) {}
    public record Receipt(long simulationId, String status) {}
}
