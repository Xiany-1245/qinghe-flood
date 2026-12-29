package com.qinghe.modelservice.service;

import com.qinghe.engine.model.ModelValidator;
import com.qinghe.engine.pojo.*;
import com.qinghe.modelservice.dto.SimulationInput;

import java.time.ZoneId;
import java.util.List;

record ModelInput(List<Observation> rows, InitialState state, ModelParams params, BasinInfo basin) {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    // 将请求转换为一期引擎的输入。
    static ModelInput from(SimulationInput input) {
        var basin = new BasinInfo();
        basin.setArea(input.basin().areaKm2());
        basin.setStepHours(input.basin().stepHours());
        var params = ModelParams.from(input.parameters());
        var v = input.initialState();
        var state = new InitialState(v.get("WU"), v.get("WL"), v.get("WD"), v.get("S"),
                v.get("QS"), v.get("QI"), v.get("QG"));
        var rows = input.observations().stream().map(ModelInput::observation).toList();

        ModelValidator.simulation(rows, state, params, basin);
        checkParameters(params, basin.getStepHours());
        return new ModelInput(rows, state, params, basin);
    }

    private static Observation observation(SimulationInput.WeatherPoint point) {
        var row = new Observation();
        row.setTime(point.time().atZoneSameInstant(ZONE).toLocalDateTime());
        row.setRainfall(point.rainMm());
        row.setEvaporation(point.emMm());
        return row;
    }

    // 检查出流系数和河道演算时段。
    private static void checkParameters(ModelParams params, int stepHours) {
        if (params.getKi() + params.getKg() > 1) {
            throw new IllegalArgumentException("KI 与 KG 之和不能超过 1");
        }
        double halfStep = stepHours / 2.0;
        double ke = params.getKe();
        if (halfStep < ke * params.getX() || halfStep > ke * (1 - params.getX())) {
            throw new IllegalArgumentException("KE、X 与时段长度不匹配");
        }
    }
}
