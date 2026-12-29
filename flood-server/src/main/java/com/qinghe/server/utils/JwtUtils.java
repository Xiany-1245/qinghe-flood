package com.qinghe.server.utils;

import com.qinghe.pojo.vo.UserVO;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtUtils {
    private static final String ISSUER = "qinghe-flood-server";
    private final SecretKey key;
    private final JwtParser parser;
    private final long expiresIn;

    public JwtUtils(@Value("${qinghe.jwt.secret}") String secret,
                    @Value("${qinghe.jwt.expires-in}") long expiresIn) {
        key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        parser = Jwts.parser().verifyWith(key).requireIssuer(ISSUER).build();
        this.expiresIn = expiresIn;
    }

    public String generate(UserVO user) {
        Instant now = Instant.now();
        return Jwts.builder().issuer(ISSUER).subject(user.username())
                .claim("uid", Long.toString(user.userId())).claim("role", user.role())
                .claim("ver", Long.toString(user.authVersion()))
                .id(UUID.randomUUID().toString()).issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expiresIn)))
                .signWith(key, Jwts.SIG.HS256).compact();
    }

    public Claims parse(String token) {
        return parser.parseSignedClaims(token).getPayload();
    }

    public long expiresIn() {
        return expiresIn;
    }
}
