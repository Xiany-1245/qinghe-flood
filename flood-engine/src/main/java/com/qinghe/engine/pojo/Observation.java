package com.qinghe.engine.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.With;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Observation {

    private LocalDateTime time;

    // 各站雨量（mm）
    private Double qingling; // 青岭
    private Double shilin;   // 石林
    private Double xikou;    // 溪口
    private Double longtan;  // 龙潭
    private Double baisha;   // 白沙
    private Double meixi;    // 梅溪

    private Double rainfall;     // 面雨量 P（mm）
    private Double evaporation;  // 蒸发皿读数 EM（mm）
    @With
    private Double observedFlow; // 实测流量 Q（m³/s）
}
