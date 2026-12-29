package com.qinghe.pojo.dto;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.OffsetDateTime;

@Data
public class ForecastQuery {
    @Positive private int page = 1;
    @Positive @Max(100) private int size = 20;
    @Positive private Long eventId;
    @Positive private Long schemeId;
    @Positive private Long sourceId;
    private OffsetDateTime from;
    private OffsetDateTime to;
    @Pattern(regexp = "QUEUED|RUNNING|FAILED|READY|REVIEW|REJECTED|ISSUED")
    private String status;
    @Pattern(regexp = "BUSINESS|REPLAY|COMPARE")
    private String kind;

    @AssertTrue
    public boolean isTimeRangeValid() {
        return from == null || to == null || !from.isAfter(to);
    }
}
