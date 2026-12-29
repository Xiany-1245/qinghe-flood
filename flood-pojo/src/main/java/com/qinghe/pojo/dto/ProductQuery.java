package com.qinghe.pojo.dto;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.OffsetDateTime;

@Data
public class ProductQuery {
    @Positive private int page = 1;
    @Positive @Max(100) private int size = 20;
    @Positive private Long eventId;
    private OffsetDateTime from;
    private OffsetDateTime to;

    @AssertTrue
    public boolean isTimeRangeValid() {
        return from == null || to == null || !from.isAfter(to);
    }
}
