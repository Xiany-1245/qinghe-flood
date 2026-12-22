package com.qinghe.engine.pojo;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class BasinRoutingResult {

    // 单位均为 m³/s
    double qs; // 地表径流流量
    double qi; // 壤中流流量
    double qg; // 地下径流流量

    // 入库断面流量
    public double getQIn() {
        return qs + qi + qg;
    }
}
