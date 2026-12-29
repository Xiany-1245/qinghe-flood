package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record JobVO(long jobId, String code, String kind, String cronExpr, String zoneId,
                    boolean enabled, Long schemeId, Long eventId) {}
