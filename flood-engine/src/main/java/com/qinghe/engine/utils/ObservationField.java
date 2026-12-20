package com.qinghe.engine.utils;

import com.qinghe.engine.pojo.Observation;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.function.BiConsumer;
import java.util.function.Function;

@RequiredArgsConstructor
enum ObservationField {
    QINGLING("P_青岭(mm)", Observation::getQingling, Observation::setQingling),
    SHILIN("P_石林(mm)", Observation::getShilin, Observation::setShilin),
    XIKOU("P_溪口(mm)", Observation::getXikou, Observation::setXikou),
    LONGTAN("P_龙潭(mm)", Observation::getLongtan, Observation::setLongtan),
    BAISHA("P_白沙(mm)", Observation::getBaisha, Observation::setBaisha),
    MEIXI("P_梅溪(mm)", Observation::getMeixi, Observation::setMeixi),
    RAINFALL("面雨量P(mm)", Observation::getRainfall, Observation::setRainfall),
    EVAPORATION("蒸发皿EM(mm)", Observation::getEvaporation, Observation::setEvaporation),
    FLOW("实测流量Q(m3/s)", Observation::getObservedFlow, Observation::setObservedFlow);

    @Getter
    private final String column;
    private final Function<Observation, Double> getter;
    private final BiConsumer<Observation, Double> setter;

    Double get(Observation row) {
        return getter.apply(row);
    }

    void set(Observation row, Double value) {
        setter.accept(row, value);
    }
}
