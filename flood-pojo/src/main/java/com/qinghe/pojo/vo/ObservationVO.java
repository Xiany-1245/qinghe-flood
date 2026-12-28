package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ObservationVO(int lineNo, OffsetDateTime time, Double rainMm, Double emMm, Double observedQ,
                            List<StationRain> stationRain, List<String> rawRow) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record StationRain(long stationId, Double rainMm) {}
}
