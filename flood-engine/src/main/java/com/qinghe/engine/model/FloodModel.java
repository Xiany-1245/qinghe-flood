package com.qinghe.engine.model;

import com.qinghe.engine.pojo.BasinInfo;
import com.qinghe.engine.pojo.InitialState;
import com.qinghe.engine.pojo.ModelParams;
import com.qinghe.engine.pojo.Observation;
import com.qinghe.engine.pojo.ModelResult;

import java.util.List;

@FunctionalInterface
public interface FloodModel {

    List<ModelResult> simulate(List<Observation> observations, InitialState initialState,
                                    ModelParams params, BasinInfo basin);
}
