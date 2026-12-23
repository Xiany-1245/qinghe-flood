package com.qinghe.engine.pojo;

import lombok.Value;

@Value
public class ForecastMetrics {

    Double dc;   // 实测流量不变时，DC 无定义，返回 null
    double rmse; // 均方根误差（m³/s）
}
