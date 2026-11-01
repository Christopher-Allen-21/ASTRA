package com.astra.security;

import com.astra.model.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class JwtTokenProvider {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String JWT_HEADER = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    private final JsonMapper jsonMapper;
    private final byte[] secretKey;
    private final long tokenValiditySeconds;

    public JwtTokenProvider(
            JsonMapper jsonMapper,
            @Value("${astra.jwt.secret:default-astra-secret-key-change-in-production-32bytes}") String jwtSecret,
            @Value("${astra.jwt.expiration-seconds:86400}") long tokenValiditySeconds
    ) {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalArgumentException("astra.jwt.secret must not be blank");
        }
        if (tokenValiditySeconds <= 0) {
            throw new IllegalArgumentException("astra.jwt.expiration-seconds must be positive");
        }
        this.jsonMapper = jsonMapper;
        this.secretKey = jwtSecret.getBytes(StandardCharsets.UTF_8);
        this.tokenValiditySeconds = tokenValiditySeconds;
    }

    public String generateToken(User user) {
        if (user == null) {
            throw new IllegalArgumentException("user is required");
        }
        return generateToken(user.getUsername(), user.getId());
    }

    public String generateToken(String username, UUID userId) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("username is required");
        }

        Instant issuedAt = Instant.now();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", username);
        if (userId != null) {
            claims.put("userId", userId.toString());
        }
        claims.put("iat", issuedAt.getEpochSecond());
        claims.put("exp", issuedAt.plusSeconds(tokenValiditySeconds).getEpochSecond());

        String encodedHeader = URL_ENCODER.encodeToString(JWT_HEADER.getBytes(StandardCharsets.UTF_8));
        String encodedClaims = URL_ENCODER.encodeToString(
                jsonMapper.writeValueAsString(claims).getBytes(StandardCharsets.UTF_8));
        String unsignedToken = encodedHeader + "." + encodedClaims;

        return unsignedToken + "." + sign(unsignedToken);
    }

    public boolean validateToken(String token) {
        return parseClaims(token).isPresent();
    }

    public Optional<String> extractUsername(String token) {
        return parseClaims(token)
                .map(claims -> claims.path("sub").asText(""))
                .filter(username -> !username.isBlank());
    }

    public Optional<UUID> extractUserId(String token) {
        return parseClaims(token)
                .map(claims -> claims.path("userId").asText(""))
                .filter(userId -> !userId.isBlank())
                .flatMap(userId -> {
                    try {
                        return Optional.of(UUID.fromString(userId));
                    } catch (IllegalArgumentException exception) {
                        return Optional.empty();
                    }
                });
    }

    public Optional<Instant> extractExpiration(String token) {
        return parseClaims(token)
                .map(claims -> claims.path("exp").asLong(0L))
                .filter(epochSeconds -> epochSeconds > 0L)
                .map(Instant::ofEpochSecond);
    }

    private Optional<JsonNode> parseClaims(String token) {
        try {
            if (token == null || token.isBlank()) {
                return Optional.empty();
            }

            String[] parts = token.split("\\.", -1);
            if (parts.length != 3) {
                return Optional.empty();
            }

            String unsignedToken = parts[0] + "." + parts[1];
            byte[] expectedSignature = sign(unsignedToken).getBytes(StandardCharsets.UTF_8);
            byte[] actualSignature = parts[2].getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(expectedSignature, actualSignature)) {
                return Optional.empty();
            }

            String payloadJson = new String(URL_DECODER.decode(parts[1]), StandardCharsets.UTF_8);
            JsonNode claims = jsonMapper.readTree(payloadJson);

            long expiration = claims.path("exp").asLong(0L);
            if (expiration <= 0L || Instant.now().getEpochSecond() >= expiration) {
                return Optional.empty();
            }

            String subject = claims.path("sub").asText("");
            if (subject.isBlank()) {
                return Optional.empty();
            }

            return Optional.of(claims);
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            SecretKeySpec keySpec = new SecretKeySpec(secretKey, HMAC_ALGORITHM);
            mac.init(keySpec);
            byte[] signature = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return URL_ENCODER.encodeToString(signature);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to sign JWT token", exception);
        }
    }
}
