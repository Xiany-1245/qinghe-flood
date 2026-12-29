package com.qinghe.modelservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record SimulationInput(
        @NotBlank @Size(max = 64) String modelVersion,
        @NotNull @Valid Basin basin,
        @NotNull Map<String, Double> parameters,
        @NotNull @Size(min = 7, max = 7) Map<String, @NotNull @PositiveOrZero Double> initialState,
        @NotEmpty List<@NotNull @Valid WeatherPoint> observations) {

    public record Basin(@NotNull Double areaKm2, @NotNull Integer stepHours) {}

    // 每个时段只接收面雨量和蒸发量。
    public record WeatherPoint(@NotNull OffsetDateTime time, @NotNull Double rainMm, @NotNull Double emMm) {}
}
