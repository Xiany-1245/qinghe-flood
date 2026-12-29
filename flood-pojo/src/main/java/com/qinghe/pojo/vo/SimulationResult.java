package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.OffsetDateTime;
import java.util.List;

public record SimulationResult(long simulationId, Status status, String modelVersion,
                               List<Point> points, Error error) {
    public enum Status { QUEUED, RUNNING, SUCCEEDED, FAILED }

    public record Receipt(long simulationId, Status status) {}

    public record Point(
            @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE) OffsetDateTime time,
            @JsonProperty(required = true) double simulatedQ) {}

    public record Error(String code, String message, String traceId) {}

    public record Health(String status, OffsetDateTime checkedAt) {}
}
