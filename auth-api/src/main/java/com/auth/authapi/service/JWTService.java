package com.auth.authapi.service;


import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;

import io.jsonwebtoken.Jwts;
import java.util.Date;
import java.util.UUID;

@Service
public class JWTService {

    @Value("${JWT_SECRET}")
    private String secretKey;

    public SecretKey getSigningKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(String email, Integer tokenVersion) {

        Date now = new Date();
        Date expiration = new Date(now.getTime()  + 15 * 60 * 1000L);
        String jti = UUID.randomUUID().toString();

        return Jwts.builder()
                .subject(email)
                .id(jti)
                .claim("tokenVersion", tokenVersion)
                .issuedAt(now)
                .expiration(expiration)
                .signWith(getSigningKey())
                .compact();
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String extractEmail(String token) {
        return extractAllClaims(token).getSubject();
    }

    public String extractJti(String token) {
        return extractAllClaims(token).getId();
    }

    public Date extractExpiration(String token){
        return extractAllClaims(token).getExpiration();
    }

    public Boolean validateToken(String token, UserDetails userDetails){
        try {
            final String email = extractEmail(token);
            final Integer tokenVersion = extractTokenVersion(token);
            return email.equals(userDetails.getUsername())
                    && userDetails.isEnabled()
                    && userDetails.isAccountNonExpired()
                    && userDetails.isAccountNonLocked()
                    && userDetails.isCredentialsNonExpired()
                    && userDetails instanceof CustomUserDetails customUserDetails
                    && tokenVersion != null
                    && tokenVersion.equals(customUserDetails.getTokenVersion());
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    public Integer extractTokenVersion(String token){
        return extractAllClaims(token).get("tokenVersion", Integer.class);
    }
}
