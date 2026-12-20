package com.qinghe.engine.pojo;

import lombok.Value;

import java.util.List;
import java.util.stream.Collectors;

@Value
public class QualityReport {
    List<Observation> observations;
    List<QualityIssue> issues;

    public boolean isValid() {
        return issues.isEmpty();
    }

    public List<Observation> requireValid() {
        if (!isValid()) {
            String details = issues.stream().map(QualityIssue::toString).collect(Collectors.joining("\n"));
            throw new IllegalArgumentException("数据校验未通过，共 " + issues.size() + " 处问题：\n" + details);
        }
        return observations;
    }
}
