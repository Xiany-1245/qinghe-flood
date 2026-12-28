package com.qinghe.server.service;

import com.qinghe.server.mapper.BatchMapper;
import com.qinghe.server.utils.ObservationCsv;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.vo.BatchVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.NoSuchElementException;

@Service
public class BatchImportService {
    private final BatchMapper mapper;
    private final ObjectMapper json;

    public BatchImportService(BatchMapper mapper, ObjectMapper json) {
        this.mapper = mapper;
        this.json = json;
    }

    @Transactional(rollbackFor = Exception.class)
    public BatchVO importCsv(long eventId, String fileName, byte[] bytes) throws JsonProcessingException {
        if (fileName == null || fileName.isBlank() || fileName.length() > 255) {
            throw new IllegalArgumentException("文件名不能为空或超过 255 个字符");
        }
        var event = mapper.event(eventId);
        if (event == null) throw new NoSuchElementException("洪水场次不存在");
        var imported = OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).truncatedTo(ChronoUnit.MILLIS);
        var result = ObservationCsv.parse(bytes, event, mapper.stations(eventId));
        var now = imported.toLocalDateTime();
        mapper.insertBatch(eventId, fileName, digest(bytes), result.status(), now);
        long batchId = mapper.lastId();
        for (var row : result.rows()) {
            mapper.insertRow(batchId, row, json.writeValueAsString(row.raw()));
            mapper.insertRain(mapper.lastId(), row.readings());
        }
        var keys = new HashSet<String>();
        int blocking = 0;
        for (var issue : result.issues()) {
            String position = issue.time() == null ? "line-" + issue.line() : issue.time().toString();
            String key = position + ":" + issue.field() + ":" + issue.kind();
            if (!keys.add(key)) continue;
            mapper.insertIssue(batchId, issue, key, now);
            if (issue.blocking()) blocking++;
        }
        return new BatchVO(batchId, eventId, fileName, result.status(), result.rows().size(),
                blocking, keys.size(), imported);
    }

    private static String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
