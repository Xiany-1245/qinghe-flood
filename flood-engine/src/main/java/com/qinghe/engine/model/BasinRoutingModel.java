package com.qinghe.engine.model;

import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.ModelResult.BasinRoutingResult;
import com.qinghe.engine.pojo.ModelResult.WaterSourceResult;

public final class BasinRoutingModel {

    private BasinRoutingModel() {
    }

    public static BasinRoutingResult calculate(WaterSourceResult source, InitialState state,
                                               ModelParams params, BasinInfo basin) {
        ModelValidator.routing(params, basin);
        ModelValidator.flows(state);
        ModelValidator.nonNegative(source.getRs(), "地表径流深");
        ModelValidator.nonNegative(source.getRi(), "壤中流深");
        ModelValidator.nonNegative(source.getRg(), "地下径流深");
        return step(source, state, params, conversionFactor(basin));
    }

    static double conversionFactor(BasinInfo basin) {
        // 1 mm 落在 1 km² 上是 1000 m³
        return basin.getArea() / (3.6 * basin.getStepHours());
    }

    static BasinRoutingResult step(WaterSourceResult source, InitialState state, ModelParams params, double u) {
        double qs = route(state.getQs(), source.getRs(), params.getCs(), u);
        double qi = route(state.getQi(), source.getRi(), params.getCi(), u);
        double qg = route(state.getQg(), source.getRg(), params.getCg(), u);
        return BasinRoutingResult.builder().qs(qs).qi(qi).qg(qg).build();
    }

    private static double route(double previous, double depth, double c, double u) {
        return c * previous + (1 - c) * u * depth;
    }
}
