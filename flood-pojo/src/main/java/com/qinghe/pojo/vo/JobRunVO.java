package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record JobRunVO(long runId, long jobId, String status, OffsetDateTime plannedAt,
                       OffsetDateTime startedAt, OffsetDateTime endedAt, Long elapsedMs,
                       Long taskId, String error) {}
