package com.qinghe.engine.pojo;

import lombok.Builder;
import lombok.Value;
import lombok.With;

import java.time.LocalDateTime;

@Value
@Builder
public class ModelResult {

    LocalDateTime time;
    EvaporationResult evaporation;
    RunoffResult runoff;
    WaterSourceResult waterSource;
    BasinRoutingResult basinRouting;

    @With
    double simulatedFlow; // 青河水文站模拟流量（m³/s）

    // 下一时段沿用三路汇流量，不能用水文站总流量代替
    public InitialState getEndState() {
        return new InitialState(runoff.getWu(), runoff.getWl(), runoff.getWd(), waterSource.getS(),
                basinRouting.getQs(), basinRouting.getQi(), basinRouting.getQg());
    }

    @Value
    @Builder
    public static class EvaporationResult {

        // 单位均为 mm
        double p;  // 面雨量
        double ep; // 蒸散发能力
        double eu; // 上层蒸散发
        double el; // 下层蒸散发
        double ed; // 深层蒸散发
        double w0; // 降雨前的总蓄水量

        // 蒸散发后、产流前的水量
        double wu;
        double wl;
        double wd;

        public double getE() {
            return eu + el + ed;
        }

        public double getPe() {
            return p - getE();
        }
    }

    @Value
    @Builder
    public static class RunoffResult {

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

    @Value
    @Builder
    public static class WaterSourceResult {

        // 单位均为 mm
        double rs; // 地表径流，含不透水区产流和溢水
        double ri; // 壤中流
        double rg; // 地下径流
        double s;  // 时段末自由水蓄量

        public double getTotalOutflow() {
            return rs + ri + rg;
        }
    }

    @Value
    @Builder
    public static class BasinRoutingResult {

        // 单位均为 m³/s
        double qs; // 地表径流流量
        double qi; // 壤中流流量
        double qg; // 地下径流流量

        // 入库断面流量
        public double getQIn() {
            return qs + qi + qg;
        }
    }
}
