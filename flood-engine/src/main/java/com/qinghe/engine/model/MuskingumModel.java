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
        Double ke = params.getKe();
        Double x = params.getX();
        Integer hours = basin.getStepHours();
        if (ke == null || !Double.isFinite(ke) || ke <= 0) {
            throw new IllegalArgumentException("河段传播时间 KE 必须大于 0");
        }
        if (x == null || !Double.isFinite(x) || x < 0 || x > 0.5) {
            throw new IllegalArgumentException("楔蓄权重 X 应在 0 到 0.5 之间");
        }
        if (hours == null || hours <= 0) {
            throw new IllegalArgumentException("时段长度必须大于 0");
        }

        double halfStep = hours / 2.0;
        double kx = ke * x;
        double denominator = ke - kx + halfStep;
        double c0 = (halfStep - kx) / denominator;
        double c1 = (halfStep + kx) / denominator;
        double c2 = (ke - kx - halfStep) / denominator;

        double[] outflow = new double[inflow.length];
        for (int i = 0; i < inflow.length; i++) {
            if (!Double.isFinite(inflow[i]) || inflow[i] < 0) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 个时段入流无效");
            }
            if (i == 0) {
                // 首时段按入流和出流相等处理
                outflow[i] = inflow[i];
            } else {
                outflow[i] = c0 * inflow[i] + c1 * inflow[i - 1] + c2 * outflow[i - 1];
            }
        }
        return outflow;
    }
}
