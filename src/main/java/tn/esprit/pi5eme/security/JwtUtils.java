package tn.esprit.pi5eme.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
@Slf4j
public class JwtUtils {

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.expiration-ms:86400000}") // 24 hours default
    private long jwtExpirationMs;

    @Value("${app.jwt.refresh-expiration-ms:604800000}") // 7 days default
    private long jwtRefreshExpirationMs = 604800000L;

    private static final String CLAIM_TOKEN_TYPE = "type";
    private static final String TYPE_ACCESS = "ACCESS";
    private static final String TYPE_REFRESH = "REFRESH";

    private SecretKey getSigningKey() {
        byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(jwtSecret);
        } catch (Exception e) {
            keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateJwtToken(Authentication authentication) {
        UserDetailsImpl userPrincipal = (UserDetailsImpl) authentication.getPrincipal();
        return generateTokenFromUsername(userPrincipal.getUsername(), userPrincipal.getId(), userPrincipal.getRole().name());
    }

    public String generateTokenFromUsername(String email, Long userId, String role) {
        return Jwts.builder()
                .subject(email)
                .claim("userId", userId)
                .claim("role", role)
                .claim(CLAIM_TOKEN_TYPE, TYPE_ACCESS)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + jwtExpirationMs))
                .signWith(getSigningKey())
                .compact();
    }

    public String generateRefreshToken(String email, Long userId, String role) {
        long ttl = jwtRefreshExpirationMs > 0 ? jwtRefreshExpirationMs : 604800000L;
        return Jwts.builder()
                .subject(email)
                .claim("userId", userId)
                .claim("role", role)
                .claim(CLAIM_TOKEN_TYPE, TYPE_REFRESH)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + ttl))
                .signWith(getSigningKey())
                .compact();
    }

    public String getUsernameFromJwtToken(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }

    public long getExpirationDurationMs() {
        return jwtExpirationMs;
    }

    public long getRefreshExpirationDurationMs() {
        return jwtRefreshExpirationMs > 0 ? jwtRefreshExpirationMs : 604800000L;
    }

    public boolean validateJwtToken(String authToken) {
        return parseClaimsSafe(authToken) != null;
    }

    /**
     * Valide un token d'acces : refuse explicitement les tokens de type REFRESH
     * afin qu'un refresh token ne puisse jamais etre utilise en Bearer sur les API metier.
     */
    public boolean validateAccessToken(String authToken) {
        Claims claims = parseClaimsSafe(authToken);
        if (claims == null) {
            return false;
        }
        String tokenType = claims.get(CLAIM_TOKEN_TYPE, String.class);
        return tokenType == null || TYPE_ACCESS.equals(tokenType);
    }

    /**
     * Valide strictement un refresh token signe (signature, expiration, claim type=REFRESH).
     */
    public String validateRefreshTokenAndGetEmail(String refreshToken) {
        Claims claims = parseClaimsSafe(refreshToken);
        if (claims == null) {
            return null;
        }
        String tokenType = claims.get(CLAIM_TOKEN_TYPE, String.class);
        if (!TYPE_REFRESH.equals(tokenType)) {
            return null;
        }
        return claims.getSubject();
    }

    private Claims parseClaimsSafe(String token) {
        try {
            return Jwts.parser().verifyWith(getSigningKey()).build().parseSignedClaims(token).getPayload();
        } catch (MalformedJwtException e) {
            log.error("Invalid JWT token: {}", e.getMessage());
        } catch (ExpiredJwtException e) {
            log.warn("JWT token is expired: {}", e.getMessage());
        } catch (UnsupportedJwtException e) {
            log.error("JWT token is unsupported: {}", e.getMessage());
        } catch (IllegalArgumentException e) {
            log.error("JWT claims string is empty: {}", e.getMessage());
        } catch (Exception e) {
            log.error("JWT validation failed: {}", e.getMessage());
        }
        return null;
    }
}

