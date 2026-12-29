package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonRawValue;
import lombok.Data;
import java.time.OffsetDateTime;
import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ForecastDetail {
    private long taskId;
    private String kind;
    private String status;
    private long batchId;
    private long schemeId;
    private long eventId;
    private Long sourceId;
    private Long runId;
    private OffsetDateTime createdAt;
    private OffsetDateTime forecastAt;
    private OffsetDateTime finishedAt;
    private Double peakQ;
    private OffsetDateTime peakAt;
    private String severity;
    private String productNo;
    private String rejectionReason;
    @JsonRawValue private String qualityNotes;
    @JsonRawValue private String metrics;
    @JsonRawValue private String failure;
    private List<Point> points;

    public record Receipt(long taskId, String kind, String status) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Point(OffsetDateTime time, double simulatedQ, Double observedQ) {}
}
