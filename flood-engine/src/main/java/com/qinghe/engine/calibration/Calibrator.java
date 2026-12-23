package com.qinghe.engine.calibration;

import com.qinghe.engine.pojo.CalibrationResult;
import com.qinghe.engine.pojo.ModelParams.ParameterRange;

import java.util.Map;

@FunctionalInterface
public interface Calibrator {

    CalibrationResult calibrate(CalibrationBatch batch, Map<String, ParameterRange> ranges);
}
