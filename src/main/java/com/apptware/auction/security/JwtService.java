package com.apptware.auction.security;

import com.apptware.auction.common.BusinessException;
import com.apptware.auction.common.ErrorCode;
import com.apptware.auction.config.AppProperties;
import com.apptware.auction.user.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {

    private final SecretKey key;
    private final AppProperties properties;
    private final Clock clock;

    public JwtService(AppProperties properties, Clock clock) {
        if (properties.getJwt().getSecret() == null || properties.getJwt().getSecret().length() < 32) {
            throw new IllegalStateException("APP_JWT_SECRET must be at least 32 characters");
        }
        this.properties = properties;
        this.clock = clock;
        this.key = Keys.hmacShaKeyFor(properties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String accessToken(UserPrincipal principal) {
        Instant now = clock.instant();
        Instant expiry = now.plusSeconds(properties.getJwt().getAccessTokenMinutes() * 60);
        return Jwts.builder()
                .subject(principal.email())
                .claim("uid", principal.id())
                .claim("role", principal.role().name())
                .claim("name", principal.fullName())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(key)
                .compact();
    }

    public long accessTokenSeconds() {
        return properties.getJwt().getAccessTokenMinutes() * 60;
    }

    public Authentication authenticate(String token) {
        UserPrincipal principal = parse(token);
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    public UserPrincipal parse(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).clock(() -> Date.from(clock.instant())).build()
                    .parseSignedClaims(token)
                    .getPayload();
            return new UserPrincipal(
                    claims.get("uid", Number.class).longValue(),
                    claims.getSubject(),
                    claims.get("name", String.class),
                    Role.valueOf(claims.get("role", String.class)),
                    "",
                    true
            );
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "Access token is invalid or expired.");
        }
    }
}
