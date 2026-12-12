package io.github.brolka.paymentapp.user;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.account.AccountProperties;
import io.github.brolka.paymentapp.account.AccountService;
import io.github.brolka.paymentapp.user.exception.EmailAlreadyTakenException;
import io.github.brolka.paymentapp.user.exception.PhoneNumberAlreadyTakenException;
import io.github.brolka.paymentapp.user.exception.UserNotFoundException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-24T22:00:00Z");
    private static final String ACCOUNT_NUMBER = "PL07109010140000000000000001";
    private Clock clock;
    private User user;

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AccountService accountService;
    private UserService userService;
    private RegisterRequestDto request;
    private AccountProperties accountProperties;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
        accountProperties = new AccountProperties("99990001", "PLN");
        userService = new UserService(userRepository, passwordEncoder, clock, accountService, accountProperties);
        request = new RegisterRequestDto("firstName", "lastName", "firstLastName@example.com", "+48123456789", "secretPassword", null);
        user = new User("firstName", "lastName", "firstLastName@example.com", "+48123456789", "hashed", NOW);
    }

    @Test
    void registerSavesUserWithHashedPassword() {
        when(userRepository.existsByEmail(request.email())).thenReturn(false);
        when(userRepository.existsByPhoneNumber(request.phoneNumber())).thenReturn(false);
        when(passwordEncoder.encode(request.password())).thenReturn("hashed");
        when(userRepository.saveAndFlush(any(User.class))).then(returnsFirstArg());

        userService.register(request);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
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

        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void registerWithExistingPhoneNumberThrowsException() {
        when(userRepository.existsByEmail(request.email())).thenReturn(false);
        when(userRepository.existsByPhoneNumber(request.phoneNumber())).thenReturn(true);

        assertThatThrownBy(() -> userService.register(request))
                .isInstanceOf(PhoneNumberAlreadyTakenException.class)
                .hasMessage("A user with this phone number already exists.");

        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void registerWithEmailTakenConcurrentlyThrowsEmailAlreadyTakenException() {
        when(userRepository.existsByEmail(request.email())).thenReturn(false);
        when(userRepository.existsByPhoneNumber(request.phoneNumber())).thenReturn(false);
        when(passwordEncoder.encode(request.password())).thenReturn("hashed");
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(uniqueViolation("unique_users_email"));

        assertThatThrownBy(() -> userService.register(request))
                .isInstanceOf(EmailAlreadyTakenException.class)
                .hasMessage("A user with this email already exists.");

        verify(userRepository).saveAndFlush(any());
    }

    @Test
    void registerWithPhoneNumberTakenConcurrentlyThrowsException() {
        when(userRepository.existsByEmail(request.email())).thenReturn(false);
        when(userRepository.existsByPhoneNumber(request.phoneNumber())).thenReturn(false);
        when(passwordEncoder.encode(request.password())).thenReturn("hashed");
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(uniqueViolation("unique_users_phone_number"));

        assertThatThrownBy(() -> userService.register(request))
                .isInstanceOf(PhoneNumberAlreadyTakenException.class)
                .hasMessage("A user with this phone number already exists.");

        verify(userRepository).saveAndFlush(any());
    }

    @Test
    void registerWithUnknownConstraintViolationRethrowsOriginalException() {
        DataIntegrityViolationException originalException = uniqueViolation("some_other_constraint");

        when(userRepository.existsByEmail(request.email())).thenReturn(false);
        when(userRepository.existsByPhoneNumber(request.phoneNumber())).thenReturn(false);
        when(passwordEncoder.encode(request.password())).thenReturn("hashed");
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(originalException);

        assertThatThrownBy(() -> userService.register(request))
                .isSameAs(originalException);

        verify(userRepository).saveAndFlush(any());
    }

    @Test
    void registerWithCurrencyOpensAccountInRequestedCurrency() {
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 42L);
            return saved;
        });
        Account account = mock(Account.class);
        when(accountService.openAccount(42L, "EUR")).thenReturn(account);
        RegisterRequestDto requestWithCurrency = new RegisterRequestDto("firstName", "lastName", "firstLastName@example.com", "+48123456789", "secretPassword", "EUR");

        RegistrationResult registrationResult = userService.register(requestWithCurrency);

        assertThat(registrationResult.account()).isSameAs(account);
    }

    @Test
    void registerWithoutCurrencyOpensAccountInDefaultCurrency() {
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 42L);
            return saved;
        });
        Account account = mock(Account.class);
        when(accountService.openAccount(42L, "PLN")).thenReturn(account);

        RegistrationResult registrationResult = userService.register(request);

        assertThat(registrationResult.account()).isSameAs(account);
    }

    @Test
    void getUserWithExistingIdReturnsUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        User foundUser = userService.getUser(1L);

        assertThat(foundUser).isSameAs(user);
    }

    @Test
    void getUserWithUnknownIdThrowsUserNotFoundException() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getUser(1L))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessage("User not found.");
    }

    private static DataIntegrityViolationException uniqueViolation(String constraintName) {
        ConstraintViolationException cause = new ConstraintViolationException(
                "duplicate key violates unique constraint",
                new SQLException(),
                constraintName);

        return new DataIntegrityViolationException("could not execute statement", cause);
    }
}
