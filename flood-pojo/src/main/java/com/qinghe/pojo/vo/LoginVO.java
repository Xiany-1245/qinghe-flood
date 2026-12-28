package com.qinghe.pojo.vo;

public record LoginVO(String accessToken, String tokenType, long expiresIn, UserVO user) {
}
