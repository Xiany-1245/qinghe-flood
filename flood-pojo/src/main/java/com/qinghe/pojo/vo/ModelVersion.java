package com.qinghe.pojo.vo;

import java.time.OffsetDateTime;

public record ModelVersion(long modelId, String versionCode, String artifactRef, OffsetDateTime registeredAt) {}
