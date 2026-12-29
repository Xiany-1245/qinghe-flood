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
            T result = operation.get();
            var detail = Map.of("key", key, "target", objectKey, "requestJson", input,
                    "resultJson", json.writeValueAsString(result));
            mapper.audit(actor, action.split("_")[0], objectKey, action, reason, json.writeValueAsString(detail));
            return result;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
