package com.qinghe.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.dto.CorrectionDTO;
import com.qinghe.pojo.entity.Station;
import com.qinghe.pojo.vo.BatchVO;
import com.qinghe.server.mapper.BatchMapper;
import com.qinghe.server.mapper.BatchQualityMapper;
import com.qinghe.server.mapper.BatchQueryMapper;
import com.qinghe.server.utils.ObservationCsv;
import org.springframework.http.HttpStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

import static com.qinghe.server.utils.ObservationCsv.*;

@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class BatchQualityService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private final BatchMapper batches;
    private final BatchQueryMapper query;
    private final BatchQualityMapper quality;
    private final ObjectMapper json;
    private final MessageService messages;

    private record Receipt(String key, CorrectionDTO request, Map<String, String> before, BatchVO result) {}

    public BatchVO correct(long batchId, long actor, String key, CorrectionDTO request) throws JsonProcessingException {
        if (request.reason() == null || request.reason().isBlank() || request.reason().length() > 512
                || request.changes() == null || request.changes().isEmpty()) {
            throw new IllegalArgumentException("请填写修正内容和理由");
        }
        return process(batchId, actor, key, request);
    }

    public BatchVO check(long batchId, long actor, String key) throws JsonProcessingException {
        return process(batchId, actor, key, null);
    }

    private BatchVO process(long batchId, long actor, String key, CorrectionDTO request) throws JsonProcessingException {
        if (batchId < 1 || !key.matches("[A-Za-z0-9._:-]{1,80}")) {
            throw new IllegalArgumentException("批次编号或请求号不合法");
        }
        String action = request == null ? "BATCH_CHECK" : "BATCH_CORRECT";
        batches.lockActor(actor);
        if (quality.lockBatch(batchId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "导入批次不存在");
        }
        String previous = quality.receipt(actor, action, key);
        if (previous != null) {
            Receipt saved = json.readerFor(Receipt.class)
                    .without(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE).readValue(previous);
            if (saved.result().batchId() != batchId || !Objects.equals(saved.request(), request)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "同一请求号不能用于不同操作内容");
            }
            return saved.result();
        }

        Map<String, String> before = new LinkedHashMap<>();
        var summary = recheck(batchId, request, before);
        var receipt = new Receipt(key, request, before, summary);
        quality.audit(actor, batchId, action, request == null ? null : request.reason(),
                json.writeValueAsString(receipt));
        return summary;
    }

    // 巡检沿用人工复检规则，只对新出现的问题发送消息。
    public BatchVO inspect(long batchId) throws JsonProcessingException {
        quality.lockBatch(batchId);
        return recheck(batchId, null, new HashMap<>());
    }

    private BatchVO recheck(long batchId, CorrectionDTO request, Map<String, String> before)
            throws JsonProcessingException {
        BatchVO batch = query.detail(batchId);
        if ("REJECTED".equals(batch.status())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "拒收批次须修复文件后重新导入");
        }
        var stations = batches.stations(batch.eventId());
        Map<Long, String> columns = new HashMap<>();
        stations.forEach(s -> columns.put(s.id(), column(s)));
        var data = currentRows(batch, columns);
        // 保留原始异常值供复检使用，面雨量自动补算时还要保留上次计算值。
        Map<Integer, String> derivedRain = restoreIssues(batch, stations, data);
        List<CorrectionDTO.Change> changes = request == null ? List.of() : request.changes();

        for (var change : changes) {
            apply(change, data, columns, before);
            if (change.field() == CorrectionDTO.Field.P && derivedRain.containsKey(change.lineNo())) {
                before.put(change.lineNo() + ":" + P, derivedRain.get(change.lineNo()));
            }
        }

        var result = ObservationCsv.recheck(data, batches.event(batch.eventId()), stations);
        Set<Integer> affected = new HashSet<>(derivedRain.keySet());
        for (var change : changes) {
            affected.add(change.lineNo());
            if (change.field() == CorrectionDTO.Field.STATION_RAIN) {
                quality.updateStation(batchId, change.lineNo(), change.stationId(), change.value());
            }
        }
        for (var row : result.rows()) {
            if (affected.contains(row.line())) quality.updateRow(batchId, row);
        }
        syncIssues(batchId, result.issues());
        quality.finish(batchId, result.status());
        return query.detail(batchId);
    }

    private Map<Integer, Map<String, String>> currentRows(BatchVO batch, Map<Long, String> columns) {
        Map<Integer, Map<String, String>> data = new LinkedHashMap<>();
        var rows = query.observations(batch.batchId(), null, null, null, 0, batch.rowCount());
        for (var row : rows) {
            var values = data.computeIfAbsent(row.lineNo(), n -> new HashMap<>());
            values.put(TIME, row.time() == null ? "" : FORMAT.format(row.time().atZoneSameInstant(ZONE)));
            values.put(P, Objects.toString(row.rainMm(), ""));
            values.put(EM, Objects.toString(row.emMm(), ""));
            values.put(Q, Objects.toString(row.observedQ(), ""));
            values.put(columns.get(row.stationId()), Objects.toString(row.stationRain(), ""));
        }
        return data;
    }

    private Map<Integer, String> restoreIssues(BatchVO batch, List<Station> stations,
                                               Map<Integer, Map<String, String>> data) {
        Map<Integer, String> derivedRain = new HashMap<>();
        Map<String, String> fields = new HashMap<>(Map.of("time", TIME, "P", P, "EM", EM, "Q", Q));
        stations.forEach(s -> fields.put(s.code(), column(s)));
        for (var issue : query.issues(batch.batchId(), false, null, 0, batch.issueCount())) {
            if (issue.lineNo() != null) {
                var row = data.get(issue.lineNo());
                if ("P".equals(issue.field())) derivedRain.put(issue.lineNo(), row.get(P));
                row.put(fields.get(issue.field()), issue.rawValue());
            }
        }
        return derivedRain;
    }

    private void apply(CorrectionDTO.Change change, Map<Integer, Map<String, String>> data,
                       Map<Long, String> columns, Map<String, String> before) {
        if (change == null || change.field() == null || change.lineNo() < 2) {
            throw new IllegalArgumentException("修正字段或行号不合法");
        }
        var row = data.get(change.lineNo());
        if (row == null) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "行号不属于该批次");
        boolean station = change.field() == CorrectionDTO.Field.STATION_RAIN;
        if (station != (change.stationId() != null)) throw new IllegalArgumentException("站点参数错误");
        String column = switch (change.field()) {
            case TIME -> TIME;
            case EM -> EM;
            case P -> P;
            case Q -> Q;
            case STATION_RAIN -> columns.get(change.stationId());
        };
        if (column == null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "雨量站不属于该场次");
        }
        String target = change.lineNo() + ":" + column;
        if (before.containsKey(target)) throw new IllegalArgumentException("同一字段不能重复修正");
        before.put(target, row.get(column));
        if (change.field() == CorrectionDTO.Field.TIME) {
            if (change.value() != null || change.time() == null || change.time().getSecond() != 0
                    || change.time().getNano() != 0) throw new IllegalArgumentException("时间须精确到分钟");
            var time = change.time().atZoneSameInstant(ZONE);
            if (time.getYear() < 1000 || time.getYear() > 9999) throw new IllegalArgumentException("时间超出范围");
            row.put(column, FORMAT.format(time));
        } else {
            Double value = change.value();
            if (change.time() != null || value == null || !Double.isFinite(value) || value < 0) {
                throw new IllegalArgumentException("修正值须为非负数");
            }
            row.put(column, value.toString());
        }
    }

    private void syncIssues(long batchId, List<Issue> issues) {
        var remaining = new HashSet<>(quality.openKeys(batchId));
        var seen = new HashSet<String>();
        var now = LocalDateTime.now(ZONE);
        for (Issue issue : issues) {
            if (!seen.add(issue.key())) continue;
            if (remaining.remove(issue.key())) {
                quality.refresh(batchId, issue.key(), issue);
            } else {
                batches.insertIssue(batchId, issue, issue.key(), now);
                messages.quality(batches.lastId(), batchId, issue.field());
            }
        }
        for (String key : remaining) quality.resolve(batchId, key);
    }
}
