package io.github.brolka.paymentapp.account;

import io.github.brolka.paymentapp.account.exception.AccountAlreadyExistsException;
import io.github.brolka.paymentapp.account.exception.AccountNotFoundException;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.currency.CurrencyRepository;
import io.github.brolka.paymentapp.currency.exception.UnsupportedCurrencyException;
import io.github.brolka.paymentapp.user.User;
import io.github.brolka.paymentapp.user.UserRepository;
import io.github.brolka.paymentapp.user.exception.UserNotFoundException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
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
public class AccountServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");
    private static final String ACCOUNT_NUMBER = "PL07109010140000000000000001";

    @Mock
    private UserRepository userRepository;
    @Mock
    private AccountRepository accountRepository;
    @Mock
    private CurrencyRepository currencyRepository;
    @Mock
    private IbanGenerator ibanGenerator;
    private AccountService accountService;
    private User user;
    @Mock
    private Currency currency;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        accountService = new AccountService(userRepository, accountRepository, currencyRepository, clock, ibanGenerator);
        user = new User("firstName", "lastName", "firstLastName@example.com", "+48123456789", "hashed", NOW);
        ReflectionTestUtils.setField(user, "id", 42L);
    }

    @Test
    void openAccountWithValidDataReturnsAccount() {
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));
        when(currencyRepository.findById("PLN")).thenReturn(Optional.of(currency));
        when(currency.getCode()).thenReturn("PLN");
        when(currency.getDefaultDailyLimit()).thenReturn(new BigDecimal("20000"));
        when(accountRepository.existsByUserIdAndCurrencyCode(42L, "PLN")).thenReturn(false);
        when(accountRepository.nextAccountNumberSequence()).thenReturn(1L);
        when(ibanGenerator.generate(1L)).thenReturn(ACCOUNT_NUMBER);
        when(accountRepository.saveAndFlush(any(Account.class))).then(returnsFirstArg());

        Account account = accountService.openAccount(42L,"PLN");

        assertThat(account.getAccountNumber()).isEqualTo(ACCOUNT_NUMBER);
        assertThat(account.getCreatedAt()).isEqualTo(NOW);
        assertThat(account.getUser()).isSameAs(user);
        assertThat(account.getCurrency()).isSameAs(currency);
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(account.getDailyLimit()).isEqualByComparingTo(new BigDecimal("20000"));
    }

    @Test
    void openAccountWithNonExistentUserThrowsUserNotFoundException() {
        when(userRepository.findById(42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.openAccount(42L,"PLN"))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessage("User not found.");

        verifyNoInteractions(currencyRepository, accountRepository, ibanGenerator);
    }

    @Test
    void openAccountWithUnsupportedCurrencyThrowsUnsupportedCurrencyException() {
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));
        when(currencyRepository.findById("SEK")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.openAccount(42L,"SEK"))
                .isInstanceOf(UnsupportedCurrencyException.class)
                .hasMessage("Currency SEK is not supported.");

        verifyNoInteractions(accountRepository, ibanGenerator);
    }

    @Test
    void openAccountWithAlreadyExistingAccountThrowsAccountAlreadyExistsException() {
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));
        when(currencyRepository.findById("PLN")).thenReturn(Optional.of(currency));
        when(currency.getCode()).thenReturn("PLN");
        when(accountRepository.existsByUserIdAndCurrencyCode(42L, "PLN")).thenReturn(true);


        assertThatThrownBy(() -> accountService.openAccount(42L, "PLN"))
                .isInstanceOf(AccountAlreadyExistsException.class)
                .hasMessage("An account in PLN already exists.");

        verify(accountRepository, never()).nextAccountNumberSequence();
        verifyNoInteractions(ibanGenerator);
        verify(accountRepository, never()).saveAndFlush(any());
    }

    @Test
    void openAccountWithConcurrentDuplicateThrowsAccountAlreadyExistsException() {
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));
        when(currencyRepository.findById("PLN")).thenReturn(Optional.of(currency));
        when(currency.getCode()).thenReturn("PLN");
        when(currency.getDefaultDailyLimit()).thenReturn(new BigDecimal("20000"));
        when(accountRepository.existsByUserIdAndCurrencyCode(42L, "PLN")).thenReturn(false);
        when(accountRepository.nextAccountNumberSequence()).thenReturn(1L);
        when(ibanGenerator.generate(1L)).thenReturn(ACCOUNT_NUMBER);

        when(accountRepository.saveAndFlush(any(Account.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key", new ConstraintViolationException("duplicate key", null, "unique_accounts_user_id_currency")));

        assertThatThrownBy(() -> accountService.openAccount(42L,"PLN"))
                .isInstanceOf(AccountAlreadyExistsException.class)
                .hasMessage("An account in PLN already exists.");
    }

    @Test
    void openAccountWithUnknownConstraintViolationRethrowsOriginalException() {
        when(userRepository.findById(42L)).thenReturn(Optional.of(user));
        when(currencyRepository.findById("PLN")).thenReturn(Optional.of(currency));
        when(currency.getCode()).thenReturn("PLN");
        when(currency.getDefaultDailyLimit()).thenReturn(new BigDecimal("20000"));
        when(accountRepository.existsByUserIdAndCurrencyCode(42L, "PLN")).thenReturn(false);
        when(accountRepository.nextAccountNumberSequence()).thenReturn(1L);
        when(ibanGenerator.generate(1L)).thenReturn(ACCOUNT_NUMBER);

        DataIntegrityViolationException exc = new DataIntegrityViolationException(
                "could not execute statement",
                new ConstraintViolationException("duplicate key violates unique constraint", new SQLException(), "unique_accounts_account_number"));


        when(accountRepository.saveAndFlush(any(Account.class))).thenThrow(exc);

        assertThatThrownBy(() -> accountService.openAccount(42L,"PLN"))
                .isSameAs(exc);
    }

    @Test
    void closeAccountSetsStatusToClosedAndReturnsAccount() {
        Account account = new Account(ACCOUNT_NUMBER, NOW, user, currency);
        when(accountRepository.findForUpdateByAccountNumberAndUserId(ACCOUNT_NUMBER, user.getId())).thenReturn(Optional.of(account));

        Account closedAccount = accountService.closeAccount(user.getId(), ACCOUNT_NUMBER);

        assertThat(closedAccount).isSameAs(account);
        assertThat(closedAccount.getStatus()).isEqualTo(AccountStatus.CLOSED);
    }

    @Test
    void closeAccountWithNonExistentAccountThrowsAccountNotFoundException() {
        when(accountRepository.findForUpdateByAccountNumberAndUserId(ACCOUNT_NUMBER, user.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.closeAccount(user.getId(), ACCOUNT_NUMBER))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessage("Account not found.");
    }

    @Test
    void changeDailyLimitSetsNewLimit() {
        Account account = new Account(ACCOUNT_NUMBER, NOW, user, currency);
        when(accountRepository.findForUpdateByAccountNumberAndUserId(ACCOUNT_NUMBER, user.getId())).thenReturn(Optional.of(account));
        when(currency.getMaxDailyLimit()).thenReturn(new BigDecimal("200000"));

        Account accountWithNewLimit = accountService.changeDailyLimit(user.getId(), ACCOUNT_NUMBER, new BigDecimal("10000"));

        assertThat(accountWithNewLimit.getDailyLimit()).isEqualByComparingTo("10000");
        assertThat(accountWithNewLimit).isSameAs(account);
    }

    @Test
    void changeDailyLimitWithNonExistentAccountThrowsAccountNotFoundException() {
        when(accountRepository.findForUpdateByAccountNumberAndUserId(ACCOUNT_NUMBER, user.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.changeDailyLimit(user.getId(), ACCOUNT_NUMBER, new BigDecimal("10000")))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessage("Account not found.");
    }
}
