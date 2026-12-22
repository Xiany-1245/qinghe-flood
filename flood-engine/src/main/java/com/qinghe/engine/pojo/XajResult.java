package com.qinghe.engine.pojo;

import lombok.Builder;
import lombok.Value;
import lombok.With;

import java.time.LocalDateTime;

@Value
@Builder
public class XajResult {

    LocalDateTime time;
    EvaporationResult evaporation;
    RunoffResult runoff;
    WaterSourceResult waterSource;
    BasinRoutingResult basinRouting;

    @With
    double simulatedFlow; // 青河水文站模拟流量（m³/s）

    // 下一时段沿用三路汇流量，不能用水文站总流量代替
    public InitialState getEndState() {
        return new InitialState(runoff.getWu(), runoff.getWl(), runoff.getWd(), waterSource.getS(),
                basinRouting.getQs(), basinRouting.getQi(), basinRouting.getQg());
    }
}
