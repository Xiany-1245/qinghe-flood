package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonRawValue;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record DailyReportVO(long runId, LocalDate reportDate, OffsetDateTime windowStart,
                            OffsetDateTime windowEnd, @JsonRawValue String services,
                            @JsonRawValue String statistics) {}
