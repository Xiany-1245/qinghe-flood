package com.qinghe.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.entity.ObservationRow;
import com.qinghe.pojo.vo.BatchVO;
import com.qinghe.pojo.vo.ObservationVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.QualityIssueVO;
import com.qinghe.server.mapper.BatchQueryMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class BatchQueryService {
    private final BatchQueryMapper mapper;
    private final ObjectMapper json;

    public BatchQueryService(BatchQueryMapper mapper, ObjectMapper json) {
        this.mapper = mapper;
        this.json = json;
    }

    public PageResult<BatchVO> batches(int page, int size, Long eventId, String status) {
        if (eventId != null && eventId < 1 || status != null &&
                !Set.of("READY", "BLOCKED", "DEGRADED", "REJECTED").contains(status)) {
            throw new IllegalArgumentException("场次或批次状态不合法");
        }
        var items = mapper.batches(eventId, status, offset(page, size), size);
        return new PageResult<>(items, page, size, mapper.countBatches(eventId, status));
    }

    public BatchVO detail(long batchId) {
        if (batchId < 1) throw new IllegalArgumentException("批次编号不合法");
        var batch = mapper.detail(batchId);
        if (batch == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "导入批次不存在");
        return batch;
    }

    public PageResult<ObservationVO> observations(long batchId, int page, int size,
                                                 OffsetDateTime from, OffsetDateTime to, Integer lineNo) {
        long offset = offset(page, size);
        if (lineNo != null && lineNo < 2 || from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("行号或时间范围不合法");
        }
        detail(batchId);
        var start = localTime(from);
        var end = localTime(to);
        var rows = mapper.observations(batchId, start, end, lineNo, offset, size);
        Map<Integer, ObservationVO> items = new LinkedHashMap<>();
        for (var row : rows) {
            var item = items.computeIfAbsent(row.lineNo(), n -> observation(row));
            item.stationRain().add(new ObservationVO.StationRain(row.stationId(), row.stationRain()));
        }
        int total = mapper.countObservations(batchId, start, end, lineNo);
        return new PageResult<>(List.copyOf(items.values()), page, size, total);
    }

    private ObservationVO observation(ObservationRow row) {
        try {
            var raw = json.readValue(row.rawRow(), String[].class);
            return new ObservationVO(row.lineNo(), row.time(), row.rainMm(), row.emMm(),
                    row.observedQ(), new ArrayList<>(), List.of(raw));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("无法读取观测原始行", ex);
        }
    }

    public PageResult<QualityIssueVO> issues(int page, int size, Long batchId, Boolean resolved, Boolean blocking) {
        if (batchId != null && batchId < 1) throw new IllegalArgumentException("批次编号不合法");
        var items = mapper.issues(batchId, resolved, blocking, offset(page, size), size);
        return new PageResult<>(items, page, size, mapper.countIssues(batchId, resolved, blocking));
    }

    private static long offset(int page, int size) {
        if (page < 1 || size < 1 || size > 100) throw new IllegalArgumentException("分页参数不合法");
        return (page - 1L) * size;
    }

    private static LocalDateTime localTime(OffsetDateTime time) {
        return time == null ? null : time.atZoneSameInstant(ZoneId.of("Asia/Shanghai")).toLocalDateTime();
    }
}
