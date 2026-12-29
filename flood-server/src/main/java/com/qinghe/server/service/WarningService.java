package com.qinghe.server.service;

import com.qinghe.pojo.vo.PageResult;
import com.qinghe.pojo.vo.WarningVO;
import com.qinghe.server.mapper.BatchMapper;
import com.qinghe.server.mapper.WarningMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WarningService {
    private final WarningMapper warnings;
    private final BatchMapper batches;

    public PageResult<WarningVO> list(int page, int size, String severity, Boolean handled) {
        var items = warnings.list(severity, handled, (page - 1L) * size, size);
        return new PageResult<>(items, page, size, warnings.count(severity, handled));
    }

    public record Handling(WarningVO warning, String conflict) {}

    // 仅首次处理写入时间和意见，重复请求返回原记录。
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Handling handle(long id, long actor, String key, String opinion) {
        batches.lockActor(actor);
        Long previous = warnings.previous(actor, key);
        if (previous != null) {
            var saved = warnings.detail(previous);
            if (previous == id && opinion.equals(saved.opinion())) return new Handling(saved, null);
            return new Handling(null, "该请求编号已用于其他处理内容");
        }

        if (warnings.handle(id) == 0) {
            var existing = warnings.detail(id);
            return new Handling(existing, existing == null ? null : "该预警已处理");
        }
        warnings.recordHandling(id, actor, key, opinion);
        return new Handling(warnings.detail(id), null);
    }
}
