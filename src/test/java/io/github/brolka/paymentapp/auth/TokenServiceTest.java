package io.github.brolka.paymentapp.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import io.github.brolka.paymentapp.config.JwtProperties;
import io.github.brolka.paymentapp.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.shaded.com.google.common.reflect.Reflection;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.AssertionsForInterfaceTypes.assertThat;

public class TokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T22:00:00Z");
    private static final Duration EXPIRATION = Duration.ofHours(1L);

    private TokenService tokenService;
    private NimbusJwtDecoder jwtDecoder;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        SecretKey key = new SecretKeySpec(new byte[32], "HmacSHA256");

        tokenService = new TokenService(
                new NimbusJwtEncoder(new ImmutableSecret<>(key)),
                        new JwtProperties("unused-in-token-service", EXPIRATION),
                        clock);

        jwtDecoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        JwtTimestampValidator timestampValidator = new JwtTimestampValidator();
        timestampValidator.setClock(clock);
        jwtDecoder.setJwtValidator(timestampValidator);
    }

    @Test
    void generateTokenContainsUserIdAndTimestamps() {
        User user = new User("firstName", "lastName", "firstLastName@example.com", "+48123456789", "hashed", NOW);
        ReflectionTestUtils.setField(user, "id", 42L);

        String token = tokenService.generateToken(user);

        Jwt jwt = jwtDecoder.decode(token);

        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getIssuedAt()).isEqualTo(NOW);
        assertThat(jwt.getExpiresAt()).isEqualTo(NOW.plus(EXPIRATION));
    }
}