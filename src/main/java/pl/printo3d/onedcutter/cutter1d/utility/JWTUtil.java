package pl.printo3d.onedcutter.cutter1d.utility;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Tokeny HS256 podpisywane sekretem z konfiguracji (app.jwt.secret / JWT_SECRET). Wcześniej sekret był
 * wpisany na sztywno ("secret") w publicznym repo, więc każdy mógł podrobić token dowolnego użytkownika.
 */
@Component
public class JWTUtil {

    public static final Duration TOKEN_VALIDITY = Duration.ofHours(12);

    private final SecretKey key;

    public JWTUtil(@Value("${app.jwt.secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("app.jwt.secret musi mieć co najmniej 32 bajty (HS256).");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
    }

    public String generateToken(UserDetails userDetails) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .subject(userDetails.getUsername())
                .issuedAt(new Date(now))
                .expiration(new Date(now + TOKEN_VALIDITY.toMillis()))
                .signWith(key)
                .compact();
    }

    /**
     * Zwraca nazwę użytkownika z poprawnego, niewygasłego tokena.
     *
     * @throws JwtException gdy token jest zły, podrobiony albo wygasły
     */
    public String validateAndGetUsername(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        return claims.getSubject();
    }
}
