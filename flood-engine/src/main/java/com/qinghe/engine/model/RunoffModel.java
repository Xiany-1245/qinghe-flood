package com.qinghe.engine.model;

import com.qinghe.engine.pojo.EvaporationResult;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.RunoffResult;

public final class RunoffModel {

    private RunoffModel() {
    }

    public static RunoffResult calculate(EvaporationResult evaporation, ModelParams params) {
        double w0 = evaporation.getW0();
        double pe = evaporation.getPe();
        if (!Double.isFinite(w0) || w0 < 0 || !Double.isFinite(pe)) {
            throw new IllegalArgumentException("期初蓄水量或净雨量无效");
        }

        double wum = nonNegative(params.getWum(), "WUM");
        double wlm = nonNegative(params.getWlm(), "WLM");
        double wdm = nonNegative(params.getWdm(), "WDM");
        double b = nonNegative(params.getB(), "B");
        double im = nonNegative(params.getIm(), "IM");
        double wm = wum + wlm + wdm;
        if (wm == 0 || !Double.isFinite(wm * (1 + b))) {
            throw new IllegalArgumentException("蓄水容量必须为正的有限数");
        }
        if (im > 1) {
            throw new IllegalArgumentException("IM 不能超过 1");
        }

        double w = Math.min(w0, wm);
        double overflow = w0 - w;
        double r = 0;
        double rim = 0;
        double fr = 0;
        if (pe > 0) {
            r = perviousRunoff(pe, w, wm, b);
            rim = pe * im;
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

    private static double nonNegative(Double value, String name) {
        if (value == null || !Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(name + " 必须是非负有限数");
        }
        return value;
    }
}
