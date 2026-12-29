package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.Map;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AuditEntry {
    private long auditId;
    private Long actorId;
    private String actorName;
    private Long taskId;
    private String objectType;
    private String objectKey;
    private String action;
    private String reason;
    private OffsetDateTime occurredAt;
    private Map<String, Object> detail;
    @JsonIgnore private String rawDetail;

    public record Change(String name, String before, String after) {}
}
