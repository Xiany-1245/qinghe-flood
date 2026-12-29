package com.qinghe.pojo.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record UserVO(long userId, String username, String displayName, String role, boolean enabled,
                     @JsonIgnore long authVersion) {}
