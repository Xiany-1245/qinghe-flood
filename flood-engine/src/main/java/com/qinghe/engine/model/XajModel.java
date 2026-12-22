package com.qinghe.engine.model;

import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.BasinRoutingResult;
import com.qinghe.engine.pojo.EvaporationResult;
import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.RunoffResult;
import com.qinghe.engine.pojo.WaterSourceResult;
import com.qinghe.engine.pojo.XajResult;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class XajModel {

    private XajModel() {
    }

    public static List<XajResult> simulate(List<Observation> observations, InitialState initialState,
                                           ModelParams params, BasinInfo basin) {
        if (observations == null || observations.isEmpty()) {
            throw new IllegalArgumentException("没有观测记录");
        }
        if (initialState == null || initialState.getS() == null) {
            throw new IllegalArgumentException("缺少初始状态或自由水蓄量");
        }
        if (params == null || basin == null || basin.getStepHours() == null || basin.getStepHours() <= 0) {
            throw new IllegalArgumentException("请检查模型参数、流域信息和时段长度");
        }

        List<XajResult> results = new ArrayList<>(observations.size());
        double[] inflow = new double[observations.size()];
        Duration step = Duration.ofHours(basin.getStepHours());
        LocalDateTime previous = null;
        InitialState state = initialState;

        for (Observation row : observations) {
            int i = results.size();
            if (row == null || row.getTime() == null) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 个时段缺少观测时间");
            }
            if (previous != null && !Duration.between(previous, row.getTime()).equals(step)) {
                throw new IllegalArgumentException("第 " + (i + 1) + " 个时段与上一时段应相隔 "
                        + basin.getStepHours() + " 小时");
            }

            EvaporationResult evaporation = EvaporationModel.calculate(row, state, params);
            RunoffResult runoff = RunoffModel.calculate(evaporation, params);
            WaterSourceResult source = WaterSourceModel.calculate(runoff, state.getS(), params);
            BasinRoutingResult flow = BasinRoutingModel.calculate(source, state, params, basin);

            XajResult result = XajResult.builder()
                    .time(row.getTime())
                    .evaporation(evaporation)
                    .runoff(runoff)
                    .waterSource(source)
                    .basinRouting(flow)
                    .build();
            results.add(result);
            inflow[i] = flow.getQIn();
            state = result.getEndState();
            previous = row.getTime();
        }

        // 河道演算需要上一时段的入流和出流，整场只初始化一次
        double[] outflow = MuskingumModel.calculate(inflow, params, basin);
        for (int i = 0; i < outflow.length; i++) {
            results.set(i, results.get(i).withSimulatedFlow(outflow[i]));
        }
        return List.copyOf(results);
    }
}
