package com.qinghe.engine.model;

import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.ModelResult.EvaporationResult;
import com.qinghe.engine.pojo.ModelResult.RunoffResult;

public final class RunoffModel {

    private RunoffModel() {
    }

    public static RunoffResult calculate(EvaporationResult evaporation, ModelParams params) {
        ModelValidator.nonNegative(evaporation.getW0(), "期初蓄水量");
        ModelValidator.finite(evaporation.getPe(), "净雨量");
        ModelValidator.capacities(params);
        ModelValidator.runoff(params);
        return step(evaporation, params);
    }

    static RunoffResult step(EvaporationResult evaporation, ModelParams params) {
        double w0 = evaporation.getW0();
        double pe = evaporation.getPe();
        double wum = params.getWum();
        double wlm = params.getWlm();
        double wdm = params.getWdm();
        double wm = wum + wlm + wdm;
        double w = Math.min(w0, wm);
        double overflow = w0 - w;
        double r = 0;
        double rim = 0;
        double fr = 0;
        if (pe > 0) {
            r = perviousRunoff(pe, w, wm, params.getB());
            rim = pe * params.getIm();
            fr = r / pe;
        }

        // 旱期保留负净雨，RIM 不从土壤蓄水中扣除
        double water = Math.min(wm, Math.max(0, w + (pe - r)));
        double wu = Math.min(water, wum);
        double wl = Math.min(water - wu, wlm);
        double wd = Math.min(water - wu - wl, wdm);

        return RunoffResult.builder()
                .perviousRunoff(r).overflow(overflow).rim(rim).fr(fr)
                .wu(wu).wl(wl).wd(wd)
                .build();
    }

    private static double perviousRunoff(double pe, double w, double wm, double b) {
        double wmm = wm * (1 + b);
        double a0 = wmm * (1 - Math.pow(1 - w / wm, 1.0 / (1 + b)));

        if (pe + a0 >= wmm) {
            return Math.max(0, pe - (wm - w));
        }

        double r = pe - (wm - w) + wm * Math.pow(1 - (pe + a0) / wmm, 1 + b);
        // 避免浮点误差使产流面积比例超出 0～1
        return Math.max(0, Math.min(r, pe));
    }
}
