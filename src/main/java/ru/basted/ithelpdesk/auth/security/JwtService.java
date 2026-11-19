package ru.basted.ithelpdesk.auth.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import ru.basted.ithelpdesk.user.entity.User;

@Component
public class JwtService {
    private static final Logger LOGGER = LoggerFactory.getLogger(JwtService.class);
    private static final String ISSUER = "ithelpdesk";
    private static final long EXPIRATION_HOURS = 24;
    private static final int MIN_SECRET_LENGTH = 32;

    /**
     * Значение из application.properties по умолчанию. Оно безопасно только для локальной
     * разработки: в профиле prod приложение отказывается стартовать с этим секретом.
     */
    private static final String DEVELOPMENT_SECRET =
            "0e25a05e5630c17c1c2f0e25a05e5630c17c1c2f0e25a05e5630c17c1c2f0e25a05e5630";

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.security.strict-secrets:false}") boolean strictSecrets
    ) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_LENGTH) {
            throw new IllegalArgumentException(
                    "Длина JWT-секрета должна быть не менее " + MIN_SECRET_LENGTH + " байт"
            );
        }
        if (DEVELOPMENT_SECRET.equals(secret)) {
            if (strictSecrets) {
                throw new IllegalStateException(
                        "Нельзя использовать секрет JWT для локальной разработки в рабочем окружении. "
                                + "Задайте переменную окружения JWT_SECRET"
                );
            }
            LOGGER.warn("Используется секрет JWT для локальной разработки. "
                    + "В рабочем окружении задайте JWT_SECRET");
        }
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.encoder = NimbusJwtEncoder.withSecretKey(key).build();
        NimbusJwtDecoder jwtDecoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        jwtDecoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
        this.decoder = jwtDecoder;
    }

    public String generateToken(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .issuedAt(now)
                .expiresAt(now.plus(EXPIRATION_HOURS, ChronoUnit.HOURS))
                .subject(user.getEmail())
                .claim("uid", user.getId())
                .claim("role", user.getRole().name())
                .claim("tv", user.getTokenVersion())
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public Jwt decode(String token) {
        return decoder.decode(token);
    }
}