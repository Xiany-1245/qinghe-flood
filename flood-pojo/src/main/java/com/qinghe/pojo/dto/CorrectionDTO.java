package com.qinghe.pojo.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record CorrectionDTO(List<Change> changes, String reason) {
    public enum Field { TIME, P, EM, Q, STATION_RAIN }

    public record Change(int lineNo, Field field, Long stationId, Double value, OffsetDateTime time) {}
}
