package com.qinghe.engine.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FloodEvent {

    private String eventId;          // 场次编号
    private String purpose;          // 率定或检验
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer periodCount;     // 时段数
    private Double totalRainfall;    // 累计面雨量（mm）
    private Double observedPeak;     // 实测洪峰（m³/s）
    private Integer peakPeriod;      // 洪峰时段，从 1 开始
    private InitialState initialState;

    public boolean isCalibration() {
        return purpose != null && purpose.matches("率定[0-9]*");
    }

    public boolean isValidation() {
        return "检验".equals(purpose);
    }
}
