package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonRawValue;
import com.qinghe.pojo.dto.Thresholds;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record BasinVO(long basinId, String name, double areaKm2, int stepHours,
                      Thresholds thresholds, List<Station> stations) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Station(long stationId, String name, String code, String kind, BigDecimal weight) {}

    public record Event(long eventId, long basinId, String code, String purpose, OffsetDateTime startAt,
                        OffsetDateTime endAt, int periodCount, @JsonRawValue String initialState) {}
}
