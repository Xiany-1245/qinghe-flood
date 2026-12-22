package com.qinghe.engine.pojo;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class EvaporationResult {

    // 单位均为 mm
    double p;  // 面雨量
    double ep; // 蒸散发能力
    double eu; // 上层蒸散发
    double el; // 下层蒸散发
    double ed; // 深层蒸散发
    double w0; // 降雨前的总蓄水量

    // 蒸散发后、产流前的水量
    double wu;
    double wl;
    double wd;

    public double getE() {
        return eu + el + ed;
    }

    public double getPe() {
        return p - getE();
    }
}
