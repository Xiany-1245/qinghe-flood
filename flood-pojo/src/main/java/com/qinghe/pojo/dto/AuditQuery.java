package com.qinghe.pojo.dto;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.OffsetDateTime;

@Data
public class AuditQuery {
    @Positive private int page = 1;
    @Positive @Max(100) private int size = 20;
    @Positive private Long eventId;
    @Positive private Long taskId;
    @Positive private Long actorId;
    @Size(min = 1, max = 255) private String objectType;
    @Size(min = 1, max = 255) private String objectKey;
    private OffsetDateTime from;
    private OffsetDateTime to;

    @AssertTrue
    public boolean isTimeRangeValid() {
        return from == null || to == null || !from.isAfter(to);
    }
}
