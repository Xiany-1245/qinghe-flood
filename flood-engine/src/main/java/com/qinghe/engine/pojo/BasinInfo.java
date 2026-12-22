package com.qinghe.engine.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BasinInfo {

    private String basinName;       // 流域名称
    private Double area;            // 流域面积
    private String outlet;          // 出口断面
    private String reservoir;       // 水库
    private Integer stepHours;      // 时段长度
    private Double flowCoefficient; // 流量换算系数
    private Integer stationCount;   // 雨量站数量

    private Map<String, Double> stationWeights; // 各雨量站的泰森权重
    private List<Double> evaporationRatios;    // 蒸散发日内分配比例

    private Integer year;         // 数据年份
    private String routingMethod; // 汇流方式
}
