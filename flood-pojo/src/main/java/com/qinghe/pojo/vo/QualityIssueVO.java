package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record QualityIssueVO(long issueId, long batchId, Integer lineNo, OffsetDateTime time,
                             String field, String rawValue, String kind, boolean blocking,
                             OffsetDateTime foundAt, OffsetDateTime resolvedAt) {
}
