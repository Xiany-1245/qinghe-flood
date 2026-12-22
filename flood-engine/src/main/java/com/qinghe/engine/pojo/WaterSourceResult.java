package com.qinghe.engine.pojo;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class WaterSourceResult {

    // 单位均为 mm
    double rs; // 地表径流，含不透水区产流和溢水
    double ri; // 壤中流
    double rg; // 地下径流
    double s;  // 时段末自由水蓄量

    public double getTotalOutflow() {
        return rs + ri + rg;
    }
}
