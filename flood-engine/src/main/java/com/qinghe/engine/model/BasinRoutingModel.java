package com.qinghe.engine.model;

import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.BasinRoutingResult;
import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.WaterSourceResult;

public final class BasinRoutingModel {

    private BasinRoutingModel() {
    }

    public static BasinRoutingResult calculate(WaterSourceResult source, InitialState state,
                                               ModelParams params, BasinInfo basin) {
        Double area = basin.getArea();
        Integer hours = basin.getStepHours();
        if (area == null || !Double.isFinite(area) || area <= 0 || hours == null || hours <= 0) {
            throw new IllegalArgumentException("流域面积和时段长度必须大于 0");
        }

        // 1 mm 落在 1 km² 上是 1000 m³，按时段秒数换算成流量
        double u = area / (3.6 * hours);
        double qs = route(state.getQs(), source.getRs(), params.getCs(), u, "地表径流");
        double qi = route(state.getQi(), source.getRi(), params.getCi(), u, "壤中流");
        double qg = route(state.getQg(), source.getRg(), params.getCg(), u, "地下径流");

        return BasinRoutingResult.builder().qs(qs).qi(qi).qg(qg).build();
    }

    private static double route(Double previous, double depth, Double c, double u, String name) {
        if (previous == null || !Double.isFinite(previous) || previous < 0) {
            throw new IllegalArgumentException(name + "的上时段流量无效");
        }
        if (!Double.isFinite(depth) || depth < 0) {
            throw new IllegalArgumentException(name + "的径流深无效");
        }
        if (c == null || !Double.isFinite(c) || c < 0 || c > 1) {
            throw new IllegalArgumentException(name + "的消退系数应在 0 到 1 之间");
        }
        return c * previous + (1 - c) * u * depth;
    }
}
