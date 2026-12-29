package com.qinghe.server.service;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.qinghe.server.mapper.VersionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.function.Supplier;

import static org.springframework.http.HttpStatus.CONFLICT;

@Service
@RequiredArgsConstructor
public class VersionAudit {
    private final VersionMapper mapper;
    private final ObjectMapper json;

    // 同一管理员重复提交相同请求时，返回首次保存的结果。
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public <T> T write(long actor, String key, String action, String objectKey, String reason,
                       Object request, Class<T> type, Supplier<T> operation) {
        return save(actor, key, action, objectKey, reason, request, type, null, operation);
    }

    // 更新前锁定原记录，保存修改前后的内容。
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public <T> T change(long actor, String key, String action, long id, String reason, Object request,
                        Class<T> type, Supplier<T> load, Supplier<T> operation) {
        return save(actor, key, action, String.valueOf(id), reason, request, type, load, operation);
    }

    private <T> T save(long actor, String key, String action, String objectKey, String reason,
                       Object request, Class<T> type, Supplier<T> load, Supplier<T> operation) {
        if (!key.matches("[A-Za-z0-9._:-]{1,80}")) throw new IllegalArgumentException("请求号格式错误");
        mapper.lockActor(actor);
        try {
            // 按固定顺序保存请求和返回原文，保留参数的全部小数位。
            String input = json.writer().with(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                    .writeValueAsString(request);
            String previous = mapper.receipt(actor, action, key);
            if (previous != null) {
                var saved = json.readTree(previous);
                if (!objectKey.equals(saved.path("target").asText())
                        || !input.equals(saved.path("requestJson").asText())) {
                    throw new ResponseStatusException(CONFLICT, "请求号已用于不同的操作内容");
                }
                return json.readerFor(type).without(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                        .readValue(saved.path("resultJson").asText());
            }
            Map<String, Object> detail = new LinkedHashMap<>();
            if (load != null) {
                T original = load.get();
                if (original == null) throw new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "记录不存在");
                detail.put("before", original);
            }
            T result = operation.get();
            detail.put("key", key);
            detail.put("target", objectKey);
            detail.put("requestJson", input);
            detail.put("resultJson", json.writeValueAsString(result));
            mapper.audit(actor, action.split("_")[0], objectKey, action, reason, json.writeValueAsString(detail));
            return result;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
