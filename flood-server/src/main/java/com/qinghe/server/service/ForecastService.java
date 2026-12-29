package com.qinghe.server.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.qinghe.pojo.dto.ForecastQuery;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.dto.ForecastRequest;
import com.qinghe.pojo.dto.SimulationRequest;
import com.qinghe.pojo.vo.ForecastDetail;
import com.qinghe.pojo.vo.ForecastDetail.Receipt;
import com.qinghe.server.mapper.*;
import lombok.RequiredArgsConstructor;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class ForecastService {
    private final ForecastMapper forecasts;
    private final BatchMapper batches;
    private final BatchQualityMapper quality;
    private final BatchQueryMapper query;
    private final SchemeMapper schemes;
    private final VersionMapper versions;
    private final ObjectMapper json;

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public Receipt submit(long actor, String key, ForecastRequest request) throws JsonProcessingException {
        // 相同预报员重复提交时返回首次回执。
        String requestKey = "manual:" + actor + ":" + DigestUtils.sha256Hex(key);
        String body = json.writer(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).writeValueAsString(request);
        batches.lockActor(actor);
        var previous = forecasts.previous(requestKey);
        if (previous != null) {
            if (!body.equals(previous.requestJson())) {
                throw new ResponseStatusException(CONFLICT, "该幂等键已用于其他起报请求");
            }
            return new Receipt(previous.taskId(), "BUSINESS", "QUEUED");
        }

        return create(actor, requestKey, request, body, null);
    }

    // 自动起报与手动起报共用质控、方案检查和快照生成。
    @Transactional(rollbackFor = Exception.class)
    public Receipt scheduled(long runId, ForecastRequest request) throws JsonProcessingException {
        return create(null, "scheduled:" + runId, request, json.writeValueAsString(request), runId);
    }

    private Receipt create(Long actor, String requestKey, ForecastRequest request, String body, Long runId)
            throws JsonProcessingException {
        quality.lockBatch(request.batchId());
        var batch = query.detail(request.batchId());
        forecasts.lockScheme(request.schemeId());
        var scheme = schemes.detail(request.schemeId());
        if (batch == null || scheme == null) {
            throw new ResponseStatusException(NOT_FOUND, "批次或方案不存在");
        }
        if (batch.blockingCount() > 0 || !List.of("READY", "DEGRADED").contains(batch.status())) {
            return null;
        }
        if (!"ACTIVE".equals(scheme.getStatus())) {
            throw new ResponseStatusException(CONFLICT, "请选择已启用的预报方案");
        }
        if (request.sourceId() != null && !forecasts.canRestart(request.sourceId(), batch.eventId())) {
            throw new ResponseStatusException(CONFLICT, "原任务不属于本场洪水或不能重新起报");
        }

        // 组装模型输入，单独保存有效实测流量。
        var event = forecasts.event(batch.eventId());
        var model = versions.model(scheme.getModelId());
        var parameters = versions.parameter(scheme.getParamId());
        Map<String, Double> state = request.initialState();
        if (state == null) {
            state = json.readValue(event.initialState(), new TypeReference<>() {});
        }
        var rows = forecasts.readings(batch.batchId());
        var weather = rows.stream().map(row ->
                new SimulationRequest.WeatherPoint(row.time(), row.rain(), row.em())).toList();
        var input = new SimulationRequest(model.versionCode(),
                new SimulationRequest.Basin(event.areaKm2(), event.stepHours()), parameters.getValues(), state, weather);
        var reference = rows.stream().map(row ->
                row.observedQ() != null && row.observedQ() >= 0 ? row.observedQ() : null).toList();

        // 冻结方案版本、流域配置、原始状态及质控依据。
        var notes = query.issues(batch.batchId(), false, null, 0, batch.issueCount()).stream()
                .map(i -> (i.lineNo() == null ? "" : "第" + i.lineNo() + "行 ") + i.field() + " " + i.kind()).toList();
        var provenance = Map.of(actor == null ? "runId" : "actorId", actor == null ? runId : actor, "requestJson", body, "event", event,
                "stations", batches.stations(batch.eventId()), "batch", batch, "scheme", scheme,
                "model", model, "parameterVersion", parameters.getVersionCode(), "qualityNotes", notes,
                "correctionIds", forecasts.corrections(String.valueOf(batch.batchId())));
        forecasts.create(requestKey, request, runId);
        long id = batches.lastId();
        forecasts.freeze(id, json.writeValueAsString(input), json.writeValueAsString(reference),
                json.writeValueAsString(provenance));
        forecasts.audit(id, actor, "FORECAST_CREATE", request.changeReason(), body);
        return new Receipt(id, "BUSINESS", "QUEUED");
    }

    // 按创建时间分页查询任务摘要。
    public PageResult<ForecastDetail> list(ForecastQuery query) {
        long offset = (long) (query.getPage() - 1) * query.getSize();
        return new PageResult<>(forecasts.list(query, offset), query.getPage(), query.getSize(),
                forecasts.count(query));
    }

    public ForecastDetail detail(long id) {
        var task = forecasts.detail(id);
        if (task == null) {
            throw new ResponseStatusException(NOT_FOUND, "预报任务不存在");
        }
        if (task.getPeakQ() != null) {
            task.setPoints(forecasts.points(id));
        }
        return task;
    }

    // 导出逐时段流量误差和起报时保存的全场指标。
    public byte[] exportErrors(ForecastDetail task) throws IOException {
        var metrics = json.readTree(task.getMetrics());
        var output = new StringWriter();
        try (var csv = new CSVPrinter(output, CSVFormat.DEFAULT)) {
            csv.printRecord("time", "simulatedQ", "observedQ", "errorQ", "dc", "rmse",
                    "peakErrorQ", "peakErrorHours", "unavailableReason");
            for (var point : task.getPoints()) {
                Double observed = point.observedQ();
                Double error = observed == null ? null : point.simulatedQ() - observed;
                csv.printRecord(point.time().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                        point.simulatedQ(), observed, error, metrics.path("dc").asText(""),
                        metrics.path("rmse").asText(""), metrics.path("peakErrorQ").asText(""),
                        metrics.path("peakErrorHours").asText(""), metrics.path("unavailableReason").asText(""));
            }
        }
        return output.toString().getBytes(StandardCharsets.UTF_8);
    }
}
