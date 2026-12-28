package com.qinghe.pojo.vo;

import java.time.OffsetDateTime;

public record BatchVO(long batchId, long eventId, String fileName, String status,
                      int rowCount, int blockingCount, int issueCount, OffsetDateTime importedAt) {
}
