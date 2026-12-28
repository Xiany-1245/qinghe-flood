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
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.databind.DeserializationFeature;

@Service
public class BatchImportService {
    private final BatchMapper mapper;
    private final ObjectMapper json;

    public BatchImportService(BatchMapper mapper, ObjectMapper json) {
        this.mapper = mapper;
        this.json = json;
    }

    public record ImportResult(String digest, BatchVO batch, String field, String error) {}

    @Transactional(rollbackFor = Exception.class)
    public ImportResult upload(long actorId, String key, long eventId, String name, byte[] bytes)
            throws JsonProcessingException {
        if (!key.matches("[A-Za-z0-9._:-]{1,80}") || eventId < 1) {
            throw new IllegalArgumentException("请求号或场次编号不合法");
        }
        String hash = digest(bytes);
        mapper.lockActor(actorId);
        String previous = mapper.findImport(actorId, key);
        if (previous != null) {
            ImportResult saved = json.readerFor(ImportResult.class)
                    .without(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE).readValue(previous);
            if (saved.batch().eventId() != eventId || !saved.batch().fileName().equals(name)
                    || !saved.digest().equals(hash)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "请求号已用于其他导入，请使用新的请求号");
            }
            return saved;
        }
        var result = save(eventId, name, bytes, hash);
        mapper.logImport(actorId, key, json.writeValueAsString(result));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public BatchVO importCsv(long eventId, String fileName, byte[] bytes) throws JsonProcessingException {
        return save(eventId, fileName, bytes, digest(bytes)).batch();
    }

    private ImportResult save(long eventId, String fileName, byte[] bytes, String hash)
            throws JsonProcessingException {
        if (fileName == null || fileName.isBlank() || fileName.length() > 255) {
            throw new IllegalArgumentException("文件名不能为空或超过 255 个字符");
        }
        var event = mapper.event(eventId);
        if (event == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "洪水场次不存在");
        var imported = OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).truncatedTo(ChronoUnit.MILLIS);
        var result = ObservationCsv.parse(bytes, event, mapper.stations(eventId));
        var now = imported.toLocalDateTime();
        mapper.insertBatch(eventId, fileName, hash, result.status(), now);
        long batchId = mapper.lastId();
        for (var row : result.rows()) {
            var raw = Map.of("columns", row.raw().keySet(), "cells", row.raw().values());
            mapper.insertRow(batchId, row, json.writeValueAsString(raw));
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
        var batch = new BatchVO(batchId, eventId, fileName, result.status(), result.rows().size(),
                blocking, keys.size(), imported);
        if ("REJECTED".equals(batch.status())) {
            var issue = result.issues().get(0);
            String line = issue.line() == null ? "" : "第 " + issue.line() + " 行";
            return new ImportResult(hash, batch, issue.field(), line + issue.raw());
        }
        return new ImportResult(hash, batch, null, null);
    }

    private static String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
