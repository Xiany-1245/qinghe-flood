package com.qinghe.engine.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class InitialState {

    // 蓄水量（mm）
    private Double wu; // 上层
    private Double wl; // 下层
    private Double wd; // 深层
    private Double s;  // 自由水

    // 初始流量（m³/s）
    private Double qs; // 地表径流
    private Double qi; // 壤中流
    private Double qg; // 地下径流
}
