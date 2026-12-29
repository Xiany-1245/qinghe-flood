package com.qinghe.server.service;

import com.qinghe.pojo.dto.Thresholds;
import com.qinghe.pojo.vo.BasinVO;
import com.qinghe.pojo.vo.PageResult;
import com.qinghe.server.mapper.BasinMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BasinService {
    private final BasinMapper basins;
    private final VersionAudit audit;

    public List<BasinVO> list() {
        return basins.list().stream().map(b -> new BasinVO(b.id(), b.name(), b.areaKm2(), b.stepHours(),
                new Thresholds(b.warnQ(), b.guaranteeQ()), basins.stations(b.id()))).toList();
    }

    public PageResult<BasinVO.Event> events(Long basinId, String purpose, int page, int size) {
        var items = basins.events(basinId, purpose, (page - 1L) * size, size);
        return new PageResult<>(items, page, size, basins.count(basinId, purpose));
    }

    // 仅更新流域配置，历史任务保留起报时的阈值。
    public Thresholds update(long actor, String key, long id, Thresholds values) {
        return audit.change(actor, key, "BASIN_THRESHOLDS", id, null, values, Thresholds.class,
                () -> basins.lock(id), () -> {
                    basins.update(id, values);
                    return values;
                });
    }
}
