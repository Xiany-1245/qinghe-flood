package com.qinghe.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qinghe.pojo.vo.ForecastDetail.Receipt;
import com.qinghe.pojo.vo.SchemeVO;
import com.qinghe.server.mapper.*;
import lombok.RequiredArgsConstructor;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class ReplayService {
    private final ReplayMapper replays;
    private final ForecastMapper forecasts;
    private final BatchMapper batches;
    private final SchemeMapper schemes;
    private final VersionService versions;
    private final ObjectMapper json;

    public static class Unavailable extends RuntimeException {
        public final int status;
        public final String code;

        Unavailable(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public Receipt start(long actor, String key, long sourceId, Long targetId) throws JsonProcessingException {
        String kind = targetId == null ? "REPLAY" : "COMPARE";
        String requestKey = kind + ":" + actor + ":" + DigestUtils.sha256Hex(key);
        batches.lockActor(actor);
        var previous = replays.previous(requestKey);
        if (previous != null) {
            if (previous.sourceId() != sourceId || targetId != null && previous.schemeId() != targetId) {
                throw new ResponseStatusException(CONFLICT, "该请求编号已用于其他任务");
            }
            return new Receipt(previous.taskId(), kind, "QUEUED");
        }

        var source = replays.source(sourceId);
        if (source == null) throw new ResponseStatusException(NOT_FOUND, "原任务不存在");
        if (!"BUSINESS".equals(source.kind()) || source.peakQ() == null) {
            throw new ResponseStatusException(CONFLICT, "请选择已有计算结果的业务任务");
        }
        if (!versions.available(source.modelVersion(), source.artifact())) {
            throw new Unavailable(409, "MODEL_ARTIFACT_MISSING", "原模型版本或制品不可用：" + source.modelVersion());
        }

        // 新任务沿用原批次和起报时刻，独立保存结果。
        var target = targetId == null ? null : targetScheme(source, targetId);
        long schemeId = target == null ? source.schemeId() : target.getSchemeId();
        replays.create(sourceId, schemeId, kind, requestKey);
        long id = batches.lastId();
        if (target == null) {
            replays.copy(id, sourceId);
        } else {
            var parameters = versions.parameter(target.getParamId());
            replays.compare(id, sourceId, json.writeValueAsString(target), parameters.getVersionCode(),
                    json.writeValueAsString(parameters.getValues()));
        }
        var detail = Map.of("sourceId", sourceId, "schemeId", schemeId, "modelVersion", source.modelVersion());
        forecasts.audit(id, actor, "FORECAST_" + kind, null, json.writeValueAsString(detail));
        return new Receipt(id, kind, "QUEUED");
    }

    private SchemeVO targetScheme(ReplayMapper.Source source, long id) {
        if (!"CALIBRATION".equals(source.purpose())) {
            throw new Unavailable(422, "VALIDATION_EVENT_LOCKED", "独立检验场次禁止选参对比");
        }
        forecasts.lockScheme(id);
        var target = schemes.detail(id);
        if (target == null) throw new ResponseStatusException(NOT_FOUND, "目标方案不存在");
        if (!List.of("TRIAL", "ACTIVE").contains(target.getStatus())
                || !Long.valueOf(target.getModelId()).equals(source.modelId())
                || Long.valueOf(target.getParamId()).equals(source.paramId())) {
            throw new ResponseStatusException(CONFLICT, "请选择同一模型、不同参数版本的试用或正式方案");
        }
        return target;
    }

    public record Comparison(long sourceId, long taskId, int differenceCount, List<ReplayMapper.Difference> points) {}

    public Comparison differences(long id) {
        var task = forecasts.taskSummary(id);
        if (task == null) throw new ResponseStatusException(NOT_FOUND, "任务不存在");
        if ("BUSINESS".equals(task.getKind()) || !"READY".equals(task.getStatus())) {
            throw new ResponseStatusException(CONFLICT, "请选择计算完成的重算或对比任务");
        }
        var points = replays.differences(id, task.getSourceId());
        int count = (int) points.stream().filter(p -> p.deltaQ() == null || p.deltaQ() != 0).count();
        return new Comparison(task.getSourceId(), id, count, points);
    }
}
