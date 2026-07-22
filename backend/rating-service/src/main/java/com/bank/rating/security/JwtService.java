package com.bank.rating.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Date;
import java.util.List;

@Service
public class JwtService {

    private final SecretKey key;
    private final long expirationMs;

    public JwtService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.expiration-ms}") long expirationMs) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    public String generateToken(String userId, String username, Collection<String> authorities) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);
        List<String> authList = List.copyOf(authorities);
        return Jwts.builder()
                .subject(username)
                .claim("userId", userId)
                .claim("authorities", authList)
                // 兼容旧客户端：取首个 authority 作为 role
                .claim("role", authList.isEmpty() ? RatingAuthorities.VIEWER : authList.get(0))
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    public String extractUsername(String token) {
        return parseClaims(token).getSubject();
    }

    public String extractUserId(String token) {
        String userId = parseClaims(token).get("userId", String.class);
        return userId != null ? userId : extractUsername(token);
    }

    @SuppressWarnings("unchecked")
    public List<String> extractAuthorities(String token) {
        Object raw = parseClaims(token).get("authorities");
        if (raw instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        String role = parseClaims(token).get("role", String.class);
        return role != null ? List.of(role) : List.of();
    }

    /** @deprecated 使用 {@link #extractAuthorities(String)} */
    @Deprecated
    public String extractRole(String token) {
        List<String> authorities = extractAuthorities(token);
        return authorities.isEmpty() ? null : authorities.get(0);
    }

    public boolean isValid(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private Claims parseClaims(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}
