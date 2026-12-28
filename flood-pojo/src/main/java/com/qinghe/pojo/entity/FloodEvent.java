package com.qinghe.pojo.entity;

import java.time.LocalDateTime;

public record FloodEvent(LocalDateTime start, LocalDateTime end, int periods, int stepHours) {
}
