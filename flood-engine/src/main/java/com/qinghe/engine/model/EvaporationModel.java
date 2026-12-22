package com.qinghe.engine.model;
import com.qinghe.engine.pojo.EvaporationResult;
import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;

public final class EvaporationModel {

    private EvaporationModel() {
    }

    public static EvaporationResult calculate(Observation observation, InitialState state, ModelParams params) {
        double p = nonNegative(observation.getRainfall(), "P");
        double em = nonNegative(observation.getEvaporation(), "EM");
        double k = nonNegative(params.getK(), "K");
        double c = nonNegative(params.getC(), "C");
        double wlm = nonNegative(params.getWlm(), "WLM");
        if (wlm == 0 || c > 1) {
            throw new IllegalArgumentException("WLM 必须大于 0，C 不能超过 1");
        }

        // 换参数后，初始蓄水量可能超过该层容量
        double wu = Math.min(nonNegative(state.getWu(), "WU"), nonNegative(params.getWum(), "WUM"));
        double wl = Math.min(nonNegative(state.getWl(), "WL"), wlm);
        double wd = Math.min(nonNegative(state.getWd(), "WD"), nonNegative(params.getWdm(), "WDM"));

        double ep = k * em;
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

    private static double nonNegative(Double value, String name) {
        if (value == null || !Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(name + " 必须是非负有限数");
        }
        return value;
    }
}
