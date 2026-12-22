package com.qinghe.engine.pojo;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class RunoffResult {

    double perviousRunoff; // 参与三水源划分的产流深（mm）
    double overflow;       // 期初超出土壤容量的水量（mm）
    double rim;            // 不透水区产流深（mm）
    double fr;             // 产流面积比例

    // 时段末各层蓄水量（mm）
    double wu;
    double wl;
    double wd;

    public double getR() {
        return perviousRunoff + overflow;
    }

    public double getTotalRunoff() {
        return getR() + rim;
    }

    public double getW() {
        return wu + wl + wd;
    }
}
