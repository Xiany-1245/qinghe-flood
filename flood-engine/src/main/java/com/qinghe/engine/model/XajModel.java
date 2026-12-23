package com.qinghe.engine.model;

import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.ModelResult;
import com.qinghe.engine.pojo.ModelResult.BasinRoutingResult;
import com.qinghe.engine.pojo.ModelResult.EvaporationResult;
import com.qinghe.engine.pojo.ModelResult.RunoffResult;
import com.qinghe.engine.pojo.ModelResult.WaterSourceResult;

import java.util.ArrayList;
import java.util.List;

public final class XajModel implements FloodModel {

    @Override
    public List<ModelResult> simulate(List<Observation> observations, InitialState initialState,
                                           ModelParams params, BasinInfo basin) {
        ModelValidator.simulation(observations, initialState, params, basin);
        double u = BasinRoutingModel.conversionFactor(basin);
        List<ModelResult> results = new ArrayList<>(observations.size());
        InitialState state = initialState;

        for (Observation row : observations) {
            EvaporationResult evaporation = EvaporationModel.step(row, state, params);
            RunoffResult runoff = RunoffModel.step(evaporation, params);
            WaterSourceResult source = WaterSourceModel.step(runoff, state.getS(), params);
            BasinRoutingResult flow = BasinRoutingModel.step(source, state, params, u);

            ModelResult result = ModelResult.builder()
                    .time(row.getTime())
                    .evaporation(evaporation)
                    .runoff(runoff)
                    .waterSource(source)
                    .basinRouting(flow)
                    .build();
            results.add(result);
            state = result.getEndState();
        }

        // 河道演算需要上一时段的入流和出流，整场只初始化一次
        double[] inflow = results.stream().mapToDouble(row -> row.getBasinRouting().getQIn()).toArray();
        double[] outflow = MuskingumModel.route(inflow, params, basin);
        for (int t = 0; t < outflow.length; t++) {
            results.set(t, results.get(t).withSimulatedFlow(outflow[t]));
        }
        return List.copyOf(results);
    }
}
