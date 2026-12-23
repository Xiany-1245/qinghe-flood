package com.qinghe.engine.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.LinkedHashMap;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ModelParams {

    // 蒸散发
    private Double k;   // 蒸发皿折算系数
    private Double wum; // 上层张力水蓄水容量（mm）
    private Double wlm; // 下层张力水蓄水容量（mm）
    private Double wdm; // 深层张力水蓄水容量（mm）
    private Double c;   // 深层蒸散发系数

    // 产流
    private Double b;  // 蓄水容量曲线指数
    private Double im; // 不透水面积比

    // 三水源划分
    private Double sm; // 自由水蓄水容量（mm）
    private Double ex; // 自由水分布曲线指数
    private Double ki; // 壤中流出流系数
    private Double kg; // 地下径流出流系数

    // 汇流
    private Double cs; // 地表径流消退系数
    private Double ci; // 壤中流消退系数
    private Double cg; // 地下径流消退系数
    private Double ke; // 马斯京根河段传播时间（h）
    private Double x;  // 马斯京根楔蓄权重

    public record ParameterRange(double min, double max, double initial, String meaning, String unit) {
    }

    public static ModelParams from(Map<String, Double> source) {
        Map<String, Double> values = new LinkedHashMap<>(source);
        ModelParams params = new ModelParams();
        params.setK(take(values, "K"));
        params.setWum(take(values, "WUM"));
        params.setWlm(take(values, "WLM"));
        params.setWdm(take(values, "WDM"));
        params.setC(take(values, "C"));
        params.setB(take(values, "B"));
        params.setIm(take(values, "IM"));
        params.setSm(take(values, "SM"));
        params.setEx(take(values, "EX"));
        params.setKi(take(values, "KI"));
        params.setKg(take(values, "KG"));
        params.setCs(take(values, "CS"));
        params.setCi(take(values, "CI"));
        params.setCg(take(values, "CG"));
        params.setKe(take(values, "KE"));
        params.setX(take(values, "X"));

        // 取完后剩下的就是表里多出来的参数
        if (!values.isEmpty()) {
            throw new IllegalArgumentException("未知参数：" + values.keySet());
        }
        return params;
    }

    private static double take(Map<String, Double> values, String name) {
        Double value = values.remove(name);
        if (value == null) {
            throw new IllegalArgumentException("缺少参数：" + name);
        }
        return value;
    }
}
