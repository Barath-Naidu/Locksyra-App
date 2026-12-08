package secure_vault.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.AbstractDeserializer;
import io.jsonwebtoken.io.AbstractSerializer;
import io.jsonwebtoken.io.Deserializer;
import io.jsonwebtoken.io.Serializer;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import secure_vault.entity.User;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.SecretKey;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

@Service
public class JwtService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final SecretKey signingKey;
    private final long accessExpirationMs;
    private final Serializer<Map<String, ?>> jsonSerializer;
    private final Deserializer<Map<String, ?>> jsonDeserializer;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-expiration-ms:900000}") long accessExpirationMs,
            ObjectMapper objectMapper) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET must be configured.");
        }
        this.signingKey = Keys.hmacShaKeyFor(deriveKeyBytes(secret));
        this.accessExpirationMs = accessExpirationMs;
        this.jsonSerializer = new AbstractSerializer<>() {
            @Override
            protected void doSerialize(Map<String, ?> map, OutputStream out) {
                objectMapper.writeValue(out, map);
            }
        };
        this.jsonDeserializer = new AbstractDeserializer<>() {
            @Override
            protected Map<String, ?> doDeserialize(Reader reader) {
                return objectMapper.readValue(reader, MAP_TYPE);
            }
        };
    }

    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .json(jsonSerializer)
                .subject(user.getEmail())
                .claim("uid", user.getId())
                .claim("role", user.getRole().name())
                .claim("type", "access")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(accessExpirationMs)))
                .signWith(signingKey)
                .compact();
    }

    public String generateMfaPendingToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .json(jsonSerializer)
                .subject(user.getEmail())
                .claim("uid", user.getId())
                .claim("type", "mfa")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(signingKey)
                .compact();
    }

    public Claims parseClaims(String token) {
        return Jwts.parser()
                .json(jsonDeserializer)
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean isValidAccessToken(String token) {
        try {
            Claims claims = parseClaims(token);
            return "access".equals(claims.get("type", String.class));
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    public Long extractUserIdFromMfaToken(String token) {
        try {
            Claims claims = parseClaims(token);
            if (!"mfa".equals(claims.get("type", String.class))) {
                return null;
            }
            Number uid = claims.get("uid", Number.class);
            return uid != null ? uid.longValue() : null;
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    public Long extractUserId(String token) {
        Claims claims = parseClaims(token);
        Number uid = claims.get("uid", Number.class);
        return uid != null ? uid.longValue() : null;
    }

    public long getAccessExpirationSeconds() {
        return accessExpirationMs / 1000L;
    }

    private static byte[] deriveKeyBytes(String secret) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            return sha256.digest(secret.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
