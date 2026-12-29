package com.qinghe.server.service;

import com.qinghe.pojo.dto.SchemeRequest;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.SchemeVO;
import com.qinghe.server.mapper.SchemeMapper;
import com.qinghe.server.mapper.VersionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

import static org.springframework.http.HttpStatus.*;

@Service
@RequiredArgsConstructor
public class SchemeService {
    private static final Set<String> SELECTABLE = Set.of("TRIAL", "ACTIVE");
    private final SchemeMapper schemes;
    private final VersionMapper versions;
    private final RegressionEvidence evidence;
    private final VersionAudit audit;

    public static class Conflict extends RuntimeException {
        public final String code;

        public Conflict(String code, String message) {
            super(message);
            this.code = code;
        }
    }

    public PageResult<SchemeVO> list(int page, int size, String code, String status, boolean selectable) {
        var items = schemes.list(code, status, selectable, (page - 1L) * size, size);
        return new PageResult<>(items, page, size, schemes.count(code, status, selectable));
    }

    public SchemeVO detail(long id, boolean selectable) {
        var scheme = schemes.detail(id);
        if (scheme == null || selectable && !SELECTABLE.contains(scheme.getStatus())) {
            throw new ResponseStatusException(NOT_FOUND, "方案版本不存在或不可见");
        }
        return scheme;
    }

    public SchemeVO save(long actor, String key, Long baseId, SchemeRequest input) {
        String action = baseId == null ? "SCHEME_CREATE" : "SCHEME_REVISE";
        String target = baseId == null ? input.code() : baseId.toString();
        return audit.write(actor, key, action, target, input.reason(), input, SchemeVO.class, () -> {
            schemes.lockVersions();
            int latest = schemes.latest(input.code());
            require(baseId != null || latest == 0, "方案编码已存在");
            if (baseId != null && (!detail(baseId, false).getCode().equals(input.code())
                    || input.reason() == null || input.reason().isBlank())) {
                throw new IllegalArgumentException("修订须沿用原方案编码并填写理由");
            }
            if (versions.model(input.modelId()) == null || versions.parameter(input.paramId()) == null) {
                throw new ResponseStatusException(NOT_FOUND, "模型或参数版本不存在");
            }
            schemes.insert(input, latest + 1);
            return detail(schemes.insertedId(), false);
        });
    }

    public void delete(long actor, String key, long id) {
        audit.write(actor, key, "SCHEME_DELETE", String.valueOf(id), null, id, SchemeVO.class, () -> {
            schemes.lockVersions();
            var draft = detail(id, false);
            if (schemes.deleteDraft(id) != 1) {
                throw new Conflict("SCHEME_REFERENCED", "只能删除未被引用的草稿");
            }
            return draft;
        });
    }

    public SchemeVO transition(long actor, String key, long id, SchemeRequest.Transition request) {
        return audit.write(actor, key, "SCHEME_TRANSITION", String.valueOf(id), request.reason(), request,
                SchemeVO.class, () -> {
                    schemes.lockVersions();
                    var target = detail(id, false);
                    switch (request.action()) {
                        case TRIAL -> {
                            require(!"ACTIVE".equals(target.getStatus()), "启用中的方案不能直接转为试用");
                            schemes.changeStatus(id, "TRIAL");
                        }
                        case DISABLE -> {
                            require(!target.getIsDefault() && target.getJobIds().isEmpty(), "请先切换默认方案和调度引用");
                            schemes.changeStatus(id, "DISABLED");
                        }
                        case SET_DEFAULT -> {
                            require("ACTIVE".equals(target.getStatus()), "默认方案必须已启用");
                            evidence.requirePass(target);
                            schemes.clearDefault();
                            schemes.makeDefault(id);
                        }
                        case ACTIVATE, ROLLBACK -> activate(target, request.action() == SchemeRequest.Action.ROLLBACK);
                    }
                    return detail(id, false);
                });
    }

    // 同编码切换时迁移调度引用，历史任务继续使用原版。
    private void activate(SchemeVO target, boolean rollback) {
        Long active = schemes.active(target.getCode());
        SchemeVO old = active == null ? null : detail(active, false);
        if (rollback) {
            require(old != null && target.getRevision() < old.getRevision()
                    && "DISABLED".equals(target.getStatus()) && "PASS".equals(target.getRegressionVerdict()),
                    "回滚目标必须为已停用的历史正式版本");
        }
        String proof = evidence.requirePass(target);
        boolean asDefault = schemes.defaultId() == null || old != null && old.getIsDefault();
        if (old != null && active != target.getSchemeId()) {
            schemes.changeStatus(active, "DISABLED");
            schemes.switchJobs(active, target.getSchemeId());
        }
        schemes.activate(target.getSchemeId(), proof, asDefault);
    }

    private void require(boolean allowed, String message) {
        if (!allowed) throw new ResponseStatusException(CONFLICT, message);
    }
}
