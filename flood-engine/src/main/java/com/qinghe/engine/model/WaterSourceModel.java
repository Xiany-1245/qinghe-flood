package com.qinghe.engine.model;

import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.RunoffResult;
import com.qinghe.engine.pojo.WaterSourceResult;

public final class WaterSourceModel {

    private WaterSourceModel() {
    }

    public static WaterSourceResult calculate(RunoffResult runoff, double initialS, ModelParams params) {
        double sm = nonNegative(params.getSm(), "SM");
        double ex = nonNegative(params.getEx(), "EX");
        double ki = nonNegative(params.getKi(), "KI");
        double kg = nonNegative(params.getKg(), "KG");
        if (sm == 0 || !Double.isFinite(sm * (1 + ex))) {
            throw new IllegalArgumentException("自由水蓄水容量必须为正的有限数");
        }
        if (!Double.isFinite(initialS)) {
            throw new IllegalArgumentException("自由水蓄量无效");
        }

        double s = Math.min(Math.max(initialS, 0), sm);
        double r = nonNegative(runoff.getPerviousRunoff(), "透水区产流");
        double fr = nonNegative(runoff.getFr(), "FR");
        if (fr > 1) {
            throw new IllegalArgumentException("FR 不能超过 1");
        }

        // 不透水区产流和期初溢水直接进入地表径流
        double rs = nonNegative(runoff.getRim(), "RIM") + nonNegative(runoff.getOverflow(), "期初溢水");
        if (r == 0 || fr == 0) {
            return WaterSourceResult.builder().rs(rs).s(s).build();
        }

        double rb = outflow(r, fr, s, sm, ex);
        double ri = ki * s * fr;
        double rg = kg * s * fr;

        // 两项之和超过可用出流时，按原比例缩减
        if (ri + rg > rb) {
            double scale = rb / (ri + rg);
            ri *= scale;
            rg *= scale;
        }
        rs += Math.max(0, rb - ri - rg);

        double nextS = s + r - rb;
        if (nextS > sm) {
            rs += nextS - sm;
            nextS = sm;
        }

        return WaterSourceResult.builder()
                .rs(rs).ri(ri).rg(rg).s(nextS)
                .build();
    }

    private static double outflow(double r, double fr, double s, double sm, double ex) {
        double smm = sm * (1 + ex);
        double au = smm * (1 - Math.pow(1 - s / sm, 1.0 / (1 + ex)));
        double depth = r - (sm - s);
        if (r + au < smm) {
            depth += sm * Math.pow(1 - (r + au) / smm, 1 + ex);
        }
        return fr * Math.max(0, Math.min(depth, r));
    }

    private static double nonNegative(Double value, String name) {
        if (value == null || !Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(name + " 必须是非负有限数");
        }
        return value;
    }
}
