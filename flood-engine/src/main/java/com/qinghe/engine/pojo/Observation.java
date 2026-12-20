package com.qinghe.engine.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 一条记录对应洪水场次 CSV 中的一个 6 小时时段。
 * 数值缺测时用 null 表示，保留实际观测到的 0。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Observation {

    private LocalDateTime time;

    // 六个雨量站的时段降雨量（mm），顺序与 CSV 表头一致
    private Double qingling; // 青岭
    private Double shilin;   // 石林
    private Double xikou;    // 溪口
    private Double longtan;  // 龙潭
    private Double baisha;   // 白沙
    private Double meixi;    // 梅溪

    private Double rainfall;     // 流域面雨量 P（mm）
    private Double evaporation;  // 蒸发皿观测值 EM（mm）
    private Double observedFlow; // 出口实测流量 Q（m³/s），用于对比模拟结果
}
