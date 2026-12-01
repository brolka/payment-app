package io.github.brolka.paymentapp.auth;

import io.github.brolka.paymentapp.auth.exception.InvalidCredentialsException;
import io.github.brolka.paymentapp.config.JwtProperties;
import io.github.brolka.paymentapp.user.User;
import io.github.brolka.paymentapp.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T22:00:00Z");
    private LoginRequestDto request;
    private User user;

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private TokenService tokenService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        request = new LoginRequestDto("firstLastName@example.com", "secret_password");
        user = new User("firstName", "lastName", "firstLastName@example.com", "+48123456789", "hashed", NOW);
        JwtProperties jwtProperties = new JwtProperties("unused-in-auth-service", Duration.ofHours(1L));
        authService = new AuthService(userRepository, passwordEncoder, tokenService, jwtProperties);
    }

    @Test
    void loginWithValidCredentialsReturnsTokenResponse() {
        when(userRepository.findByEmail(request.email())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.password(), user.getPasswordHash())).thenReturn(true);
        when(tokenService.generateToken(user)).thenReturn("generated_token");

        LoginResponseDto response = authService.login(request);

        assertThat(response.accessToken()).isEqualTo("generated_token");
        assertThat(response.expiresIn()).isEqualTo(3600);
        assertThat(response.tokenType()).isEqualTo("Bearer");
    }

    @Test
    void loginWithUnknownEmailThrowsInvalidCredentialsException() {
        when(userRepository.findByEmail(request.email())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password.");

        verify(tokenService, never()).generateToken(any());
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void loginWithInvalidPasswordThrowsInvalidCredentialsException() {
        when(userRepository.findByEmail(request.email())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.password(), user.getPasswordHash())).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password.");

        verify(tokenService, never()).generateToken(any());
    }
}
