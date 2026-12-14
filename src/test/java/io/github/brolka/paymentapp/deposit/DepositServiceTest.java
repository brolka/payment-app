package io.github.brolka.paymentapp.deposit;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.account.AccountRepository;
import io.github.brolka.paymentapp.account.exception.AccountNotFoundException;
import io.github.brolka.paymentapp.common.RequestHasher;
import io.github.brolka.paymentapp.common.exception.IdempotencyKeyConflictException;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class DepositServiceTest {

    private static final String ACCOUNT_NUMBER = "PL07109010140000000000000001";
    private static final Instant NOW = Instant.parse("2026-12-13T12:00:00Z");
    private Account account;

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private DepositRepository depositRepository;
    private DepositService depositService;



    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        depositService = new DepositService(depositRepository, accountRepository, clock);
        Currency pln = mock(Currency.class);
        lenient().when(pln.getFractionDigits()).thenReturn((short) 2);
        when(pln.getDefaultDailyLimit()).thenReturn(new BigDecimal("20000.0000"));
        User user = new User("John", "Smith", "john_smith@example.com", "+48001001001", "hash", NOW);
        account = new Account(ACCOUNT_NUMBER, NOW, user, pln);
        ReflectionTestUtils.setField(account, "id", 42L);
    }

    @Test
    void depositWithNewIdempotencyKeyCreatesDeposit() {
        when(accountRepository.findForUpdateByAccountNumberAndUserId(ACCOUNT_NUMBER, 43L)).thenReturn(Optional.of(account));
        when(depositRepository.findByAccountIdAndIdempotencyKey(account.getId(), "key")).thenReturn(Optional.empty());
        when(depositRepository.saveAndFlush(any(Deposit.class))).thenAnswer(invocation -> invocation.getArgument(0));
        account.credit(BigDecimal.valueOf(50));

        DepositResult depositResult = depositService.deposit("key", 43L, ACCOUNT_NUMBER, BigDecimal.valueOf(100));

        assertThat(depositResult.deposit().getAccount().getAccountNumber()).isEqualTo(ACCOUNT_NUMBER);
        assertThat(depositResult.deposit().getCreatedAt()).isEqualTo(NOW);
        assertThat(depositResult.deposit().getAmount()).isEqualByComparingTo("100");
        assertThat(depositResult.newDeposit()).isTrue();
        assertThat(account.getBalance()).isEqualByComparingTo("150");
        assertThat(depositResult.deposit().getAccount()).isSameAs(account);
    }

    @Test
    void depositToNonExistentAccountThrowsAccountNotFoundException() {
        when(accountRepository.findForUpdateByAccountNumberAndUserId(ACCOUNT_NUMBER, 43L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> depositService.deposit("key", 43L, ACCOUNT_NUMBER, BigDecimal.valueOf(100)))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessage("Account not found.");

        verifyNoInteractions(depositRepository);
    }

    @Test
    void depositWithSameIdempotencyKeyAndSameRequestReturnsExistingDeposit() {
        when(accountRepository.findForUpdateByAccountNumberAndUserId(ACCOUNT_NUMBER, 43L)).thenReturn(Optional.of(account));
        String requestHash = RequestHasher.sha256(ACCOUNT_NUMBER + "|100");

        Deposit existingDeposit = new Deposit(account, BigDecimal.valueOf(100), "key", requestHash, NOW);
        when(depositRepository.findByAccountIdAndIdempotencyKey(account.getId(), "key")).thenReturn(Optional.of(existingDeposit));
        account.credit(BigDecimal.valueOf(100));

        DepositResult depositResult = depositService.deposit("key", 43L, ACCOUNT_NUMBER, BigDecimal.valueOf(100));

        assertThat(account.getBalance()).isEqualByComparingTo("100");
        assertThat(depositResult.newDeposit()).isFalse();
        assertThat(depositResult.deposit()).isSameAs(existingDeposit);

        verify(depositRepository, never()).saveAndFlush(any());
    }

    @Test
    void depositWithSameIdempotencyKeyAndDifferentRequestThrowsIdempotencyKeyConflictException() {
        when(accountRepository.findForUpdateByAccountNumberAndUserId(ACCOUNT_NUMBER, 43L)).thenReturn(Optional.of(account));
        String requestHash = RequestHasher.sha256(ACCOUNT_NUMBER + "|100");

        Deposit existingDeposit = new Deposit(account, BigDecimal.valueOf(100), "key", requestHash, NOW);
        when(depositRepository.findByAccountIdAndIdempotencyKey(account.getId(), "key")).thenReturn(Optional.of(existingDeposit));
        account.credit(BigDecimal.valueOf(100));

        assertThatThrownBy(() -> depositService.deposit("key", 43L, ACCOUNT_NUMBER, BigDecimal.valueOf(200)))
                .isInstanceOf(IdempotencyKeyConflictException.class)
                .hasMessage("Idempotency-Key was already used for a different request.");

        assertThat(account.getBalance()).isEqualByComparingTo("100");

        verify(depositRepository, never()).saveAndFlush(any());
    }

    @Test
    void depositWithSameIdempotencyKeyAndAmountWithTrailingZerosReturnsExistingDeposit() {
        when(accountRepository.findForUpdateByAccountNumberAndUserId(ACCOUNT_NUMBER, 43L)).thenReturn(Optional.of(account));
        String requestHash = RequestHasher.sha256(ACCOUNT_NUMBER + "|100");

        Deposit existingDeposit = new Deposit(account, BigDecimal.valueOf(100), "key", requestHash, NOW);
        when(depositRepository.findByAccountIdAndIdempotencyKey(account.getId(), "key")).thenReturn(Optional.of(existingDeposit));
        account.credit(BigDecimal.valueOf(100));

        DepositResult depositResult = depositService.deposit("key", 43L, ACCOUNT_NUMBER, new BigDecimal("100.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("100");
        assertThat(depositResult.newDeposit()).isFalse();
        assertThat(depositResult.deposit()).isSameAs(existingDeposit);

        verify(depositRepository, never()).saveAndFlush(any());
    }
}
