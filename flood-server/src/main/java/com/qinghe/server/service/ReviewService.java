package com.qinghe.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.vo.ForecastDetail;
import com.qinghe.pojo.vo.UserVO;
import com.qinghe.server.mapper.BatchMapper;
import com.qinghe.server.mapper.ForecastMapper;
import com.qinghe.server.mapper.ReviewMapper;
import com.qinghe.server.mapper.ProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class ReviewService {
    private final BatchMapper batches;
    private final ForecastMapper forecasts;
    private final ReviewMapper reviews;
    private final ProductMapper products;
    private final ObjectMapper json;
    private final MessageService messages;

    @RequiredArgsConstructor
    public enum Action {
        SUBMIT("READY", "REVIEW", "LEADER", "预报待审核"),
        REJECT("REVIEW", "REJECTED", "FORECASTER", "预报已驳回"),
        ISSUE("REVIEW", "ISSUED", "FORECASTER", "预报已签发");

        final String from;
        final String to;
        final String recipient;
        final String title;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public JsonNode review(long id, UserVO user, String key, Action action, String reason)
            throws JsonProcessingException {
        // 同一操作重复提交时返回原回执。
        String code = "FORECAST_" + action.name();
        batches.lockActor(user.userId());
        var receipt = reviews.receipt(user.userId(), code, key);
        if (receipt != null) {
            if (receipt.taskId() != id || !Objects.equals(receipt.reason(), reason)) {
                throw new ResponseStatusException(CONFLICT, "该请求编号已用于其他审核操作");
            }
            return json.readTree(receipt.response());
        }

        // 仅允许业务任务按审核顺序流转。
        if (reviews.transition(id, action.from, action.to) == 0) {
            if (forecasts.taskSummary(id) == null) {
                throw new ResponseStatusException(NOT_FOUND, "预报任务不存在");
            }
            throw new ResponseStatusException(CONFLICT, "任务类型或当前状态不允许该操作");
        }

        var task = forecasts.taskSummary(id);
        var audit = json.createObjectNode().put("key", key).put("from", action.from).put("to", action.to);
        JsonNode response;
        String message;
        if (action == Action.ISSUE) {
            response = publish(task, user);
            String number = response.get("productNo").asText();
            audit.put("productNo", number);
            message = "产品 " + number + " 已发布。";
        } else {
            response = json.valueToTree(task);
            audit.set("response", response);
            message = "预报任务 " + id + (action == Action.SUBMIT ? " 已提交，请审核。" : " 已驳回，请查看驳回原因。");
        }
        forecasts.audit(id, user.userId(), code, reason, audit.toString());
        messages.task(id, action.to, action.title, message, action.recipient);
        return response;
    }

    // 用起报快照和计算结果生成正式产品。
    private JsonNode publish(ForecastDetail task, UserVO signer) throws JsonProcessingException {
        long id = task.getTaskId();
        var source = json.readTree(reviews.provenance(id));
        var event = source.required("event");
        var scheme = source.required("scheme");
        var now = OffsetDateTime.now(ZoneOffset.ofHours(8)).truncatedTo(ChronoUnit.MILLIS);
        String number = "QH-" + now.format(DateTimeFormatter.ofPattern("yyyyMMdd")) + "-%03d".formatted(id);
        var product = json.createObjectNode()
                .put("productNo", number).put("taskId", id)
                .put("eventCode", event.required("code").asText())
                .put("schemeCode", scheme.required("code").asText())
                .put("revision", scheme.required("revision").asInt())
                .put("modelVersion", source.required("model").required("versionCode").asText())
                .put("paramVersion", source.required("parameterVersion").asText())
                .put("signedBy", signer.userId()).put("signerName", signer.displayName())
                .put("signedAt", now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)).put("peakQ", task.getPeakQ())
                .put("peakAt", task.getPeakAt().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
                .put("severity", task.getSeverity());
        product.putObject("thresholds").put("warnQ", event.required("warnQ").asDouble())
                .put("guaranteeQ", event.required("guaranteeQ").asDouble());
        product.set("qualityNotes", source.required("qualityNotes"));
        product.set("points", json.valueToTree(forecasts.points(id)));
        reviews.publish(id, number, signer.userId(), now, product.toString());
        // 首次签发和历史查询都返回已入库的产品。
        return json.readTree(products.content(number));
    }
}
