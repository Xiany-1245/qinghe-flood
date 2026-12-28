package com.qinghe.pojo.entity;

import java.math.BigDecimal;

public record Station(long id, String code, String name, BigDecimal weight) {
}
