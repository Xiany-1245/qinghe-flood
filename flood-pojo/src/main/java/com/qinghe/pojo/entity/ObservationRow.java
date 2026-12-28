package com.qinghe.pojo.entity;

import java.time.OffsetDateTime;

public record ObservationRow(int lineNo, OffsetDateTime time, Double rainMm, Double emMm, Double observedQ,
                             String rawRow, long stationId, Double stationRain) {
}
