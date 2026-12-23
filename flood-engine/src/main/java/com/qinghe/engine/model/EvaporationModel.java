package com.qinghe.engine.model;

import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.ModelResult.EvaporationResult;

public final class EvaporationModel {

    private EvaporationModel() {
    }

    public static EvaporationResult calculate(Observation observation, InitialState state, ModelParams params) {
        ModelValidator.weather(observation);
        ModelValidator.storage(state);
        ModelValidator.evaporation(params);
        return step(observation, state, params);
    }

    static EvaporationResult step(Observation observation, InitialState state, ModelParams params) {
        double p = observation.getRainfall();
        double ep = params.getK() * observation.getEvaporation();
        double c = params.getC();
        double wlm = params.getWlm();

        // 调整参数后，初始蓄水量可能超过该层容量
        double wu = Math.min(state.getWu(), params.getWum());
        double wl = Math.min(state.getWl(), wlm);
        double wd = Math.min(state.getWd(), params.getWdm());

        double eu = Math.min(wu + p, ep);
        double el = 0;
        double ed = 0;
        double remaining = ep - eu;

        if (remaining > 0) {
            if (wl >= c * wlm) {
                el = Math.min(remaining * wl / wlm, wl);
            } else if (wl >= c * remaining) {
                el = c * remaining;
            } else {
                el = wl;
                ed = Math.min(c * remaining - el, wd);
            }
        }

        // 降雨已计入上层，产流前不能把超出 WUM 的水截掉
        return EvaporationResult.builder()
                .p(p).ep(ep).eu(eu).el(el).ed(ed)
                .w0(wu + wl + wd)
                .wu(wu + p - eu).wl(wl - el).wd(wd - ed)
                .build();
    }
}
