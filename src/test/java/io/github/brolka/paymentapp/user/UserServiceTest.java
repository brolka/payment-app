package io.github.brolka.paymentapp.user;

import io.github.brolka.paymentapp.user.exception.EmailAlreadyTakenException;
import io.github.brolka.paymentapp.user.exception.PhoneNumberAlreadyTakenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-24T22:00:00Z");
    private Clock clock;

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    private UserService userService;
    private RegisterRequestDto request;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
        userService = new UserService(userRepository, passwordEncoder, clock);
        request = new RegisterRequestDto("firstName", "lastName", "firstLastName@example.com", "+48123456789", "secretPassword");
    }

    @Test
    void registerSavesUserWithHashedPassword() {
        when(userRepository.existsByEmail(request.email())).thenReturn(false);
        when(userRepository.existsByPhoneNumber(request.phoneNumber())).thenReturn(false);
        when(passwordEncoder.encode(request.password())).thenReturn("hashed");

        userService.register(request);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User savedUser = captor.getValue();

        assertThat(savedUser.getEmail()).isEqualTo(request.email());
        assertThat(savedUser.getPhoneNumber()).isEqualTo(request.phoneNumber());
        assertThat(savedUser.getPasswordHash()).isEqualTo("hashed");
        assertThat(savedUser.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void registerWithExistingEmailThrowsException() {
        when(userRepository.existsByEmail(request.email())).thenReturn(true);

        assertThatThrownBy(() -> userService.register(request))
                .isInstanceOf(EmailAlreadyTakenException.class)
                .hasMessage("A user with this email already exists.");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void registerWithExistingPhoneNumberThrowsException() {
        when(userRepository.existsByEmail(request.email())).thenReturn(false);
        when(userRepository.existsByPhoneNumber(request.phoneNumber())).thenReturn(true);

        assertThatThrownBy(() -> userService.register(request))
                .isInstanceOf(PhoneNumberAlreadyTakenException.class)
                .hasMessage("A user with this phone number already exists.");

        verify(userRepository, never()).save(any(User.class));
    }
}
