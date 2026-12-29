package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SchemeVO {
    private long schemeId;
    private int revision;
    private String code;
    private String name;
    private long modelId;
    private long paramId;
    private String sourceRef;
    private String status;
    private Boolean isDefault;
    private String regressionVerdict;
    private List<Long> jobIds;
}
