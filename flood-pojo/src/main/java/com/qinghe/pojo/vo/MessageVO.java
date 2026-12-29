package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MessageVO(long messageId, @JsonIgnore long userId, String type, String title, String body,
                        Long taskId, Long batchId, OffsetDateTime createdAt, OffsetDateTime readAt) {}
