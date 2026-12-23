package com.qinghe.engine.model;

import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.ModelResult.RunoffResult;
import com.qinghe.engine.pojo.ModelResult.WaterSourceResult;

public final class WaterSourceModel {

    private WaterSourceModel() {
    }

    public static WaterSourceResult calculate(RunoffResult runoff, double initialS, ModelParams params) {
        ModelValidator.waterSource(params);
        ModelValidator.finite(initialS, "自由水蓄量");
        ModelValidator.nonNegative(runoff.getPerviousRunoff(), "透水区产流");
        ModelValidator.ratio(runoff.getFr(), "FR");
        ModelValidator.nonNegative(runoff.getRim(), "RIM");
        ModelValidator.nonNegative(runoff.getOverflow(), "期初溢水");
        return step(runoff, initialS, params);
    }

    static WaterSourceResult step(RunoffResult runoff, double initialS, ModelParams params) {
        double sm = params.getSm();
        double s = Math.min(Math.max(initialS, 0), sm);
        double r = runoff.getPerviousRunoff();
        double fr = runoff.getFr();

        // 不透水区产流和期初溢水直接进入地表径流
        double rs = runoff.getRim() + runoff.getOverflow();
        if (r == 0 || fr == 0) {
            return WaterSourceResult.builder().rs(rs).s(s).build();
        }

        double rb = outflow(r, fr, s, sm, params.getEx());
        double ri = params.getKi() * s * fr;
        double rg = params.getKg() * s * fr;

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
}
