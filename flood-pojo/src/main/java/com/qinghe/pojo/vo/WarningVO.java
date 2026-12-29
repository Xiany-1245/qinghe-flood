package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonRawValue;
import java.time.OffsetDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record WarningVO(long taskId, String severity, double peakQ, OffsetDateTime peakAt,
                        @JsonRawValue String thresholds, OffsetDateTime createdAt,
                        OffsetDateTime handledAt, String opinion) {}
