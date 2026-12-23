package com.qinghe.engine.model;

import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.ModelParams;

public final class MuskingumModel {

    private MuskingumModel() {
    }

    // 入流和出流均按时间顺序排列，单位为 m³/s
    public static double[] calculate(double[] inflow, ModelParams params, BasinInfo basin) {
        if (inflow == null || inflow.length == 0) {
            throw new IllegalArgumentException("入流序列不能为空");
        }
        ModelValidator.river(params);
        ModelValidator.stepHours(basin.getStepHours());
        return route(inflow, params, basin);
    }

    static double[] route(double[] inflow, ModelParams params, BasinInfo basin) {
        for (int i = 0; i < inflow.length; i++) {
            if (!Double.isFinite(inflow[i]) || inflow[i] < 0) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 个时段入流无效");
            }
        }

        double ke = params.getKe();
        double halfStep = basin.getStepHours() / 2.0;
        double kx = ke * params.getX();
        double denominator = ke - kx + halfStep;
        double c0 = (halfStep - kx) / denominator;
        double c1 = (halfStep + kx) / denominator;
        double c2 = (ke - kx - halfStep) / denominator;

        double[] outflow = new double[inflow.length];
        outflow[0] = inflow[0];
        for (int i = 1; i < inflow.length; i++) {
            outflow[i] = c0 * inflow[i] + c1 * inflow[i - 1] + c2 * outflow[i - 1];
        }
        return outflow;
    }
}
