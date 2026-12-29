package com.qinghe.engine.model;

import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

public final class ModelValidator {

    private ModelValidator() {
    }

    public static void simulation(List<Observation> rows, InitialState state, ModelParams params, BasinInfo basin) {
        if (rows == null || rows.isEmpty()) {
            throw new IllegalArgumentException("没有观测记录");
        }
        if (state == null || params == null || basin == null) {
            throw new IllegalArgumentException("缺少初始状态、模型参数或流域信息");
        }
        storage(state);
        finite(state.getS(), "自由水蓄量");
        flows(state);
        evaporation(params);
        runoff(params);
        waterSource(params);
        routing(params, basin);
        river(params);

        observations(rows, Duration.ofHours(basin.getStepHours()));
    }

    private static void observations(List<Observation> rows, Duration step) {
        LocalDateTime previous = null;
        int period = 0;
        for (Observation row : rows) {
            period++;
            if (row == null || row.getTime() == null) {
                throw new IllegalArgumentException("第 " + period + " 个时段缺少观测时间");
            }
            if (previous != null && !Duration.between(previous, row.getTime()).equals(step)) {
                throw new IllegalArgumentException("第 " + period + " 个时段与上一时段应相隔 "
                        + step.toHours() + " 小时");
            }
            weather(row);
            previous = row.getTime();
        }
    }

    // 预报时只需要面雨量和蒸发皿读数
    static void weather(Observation row) {
        nonNegative(row.getRainfall(), "P");
        nonNegative(row.getEvaporation(), "EM");
    }

    static void storage(InitialState state) {
        nonNegative(state.getWu(), "WU");
        nonNegative(state.getWl(), "WL");
        nonNegative(state.getWd(), "WD");
    }

    static void flows(InitialState state) {
        nonNegative(state.getQs(), "QS");
        nonNegative(state.getQi(), "QI");
        nonNegative(state.getQg(), "QG");
    }

    static void capacities(ModelParams params) {
        nonNegative(params.getWum(), "WUM");
        nonNegative(params.getWlm(), "WLM");
        nonNegative(params.getWdm(), "WDM");
    }

    static void evaporation(ModelParams params) {
        capacities(params);
        if (params.getWlm() == 0) {
            throw new IllegalArgumentException("蒸散发计算要求 WLM 大于 0");
        }
        nonNegative(params.getK(), "K");
        ratio(params.getC(), "C");
    }

    static void runoff(ModelParams params) {
        nonNegative(params.getB(), "B");
        ratio(params.getIm(), "IM");
        double wm = params.getWum() + params.getWlm() + params.getWdm();
        positive(wm * (1 + params.getB()), "蓄水容量");
    }

    static void waterSource(ModelParams params) {
        nonNegative(params.getEx(), "EX");
        nonNegative(params.getKi(), "KI");
        nonNegative(params.getKg(), "KG");
        positive(params.getSm(), "SM");
        finite(params.getSm() * (1 + params.getEx()), "自由水蓄水容量");
    }

    static void routing(ModelParams params, BasinInfo basin) {
        positive(basin.getArea(), "流域面积");
        stepHours(basin.getStepHours());
        ratio(params.getCs(), "CS");
        ratio(params.getCi(), "CI");
        ratio(params.getCg(), "CG");
    }

    static void river(ModelParams params) {
        positive(params.getKe(), "KE");
        range(params.getX(), 0.5, "X");
    }

    static void stepHours(Integer hours) {
        if (hours == null || hours <= 0) {
            throw new IllegalArgumentException("时段长度必须大于 0");
        }
    }

    static void finite(Double value, String name) {
        if (value == null || !Double.isFinite(value)) {
            throw new IllegalArgumentException(name + " 必须是有限数");
        }
    }

    static void nonNegative(Double value, String name) {
        finite(value, name);
        if (value < 0) {
            throw new IllegalArgumentException(name + " 不能为负数");
        }
    }

    static void positive(Double value, String name) {
        finite(value, name);
        if (value <= 0) {
            throw new IllegalArgumentException(name + " 必须大于 0");
        }
    }

    static void ratio(Double value, String name) {
        range(value, 1, name);
    }

    private static void range(Double value, double max, String name) {
        nonNegative(value, name);
        if (value > max) {
            throw new IllegalArgumentException(name + " 不能超过 " + max);
        }
    }
}
