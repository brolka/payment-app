package io.github.brolka.paymentapp.deposit;

import io.github.brolka.paymentapp.TestcontainersConfiguration;
import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.account.AccountRepository;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.currency.CurrencyRepository;
import io.github.brolka.paymentapp.user.User;
import io.github.brolka.paymentapp.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(TestcontainersConfiguration.class)
@AutoConfigureTestDatabase( replace = AutoConfigureTestDatabase.Replace.NONE)
class DepositRepositoryTest {

    @Autowired
    private DepositRepository depositRepository;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private CurrencyRepository currencyRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private TestEntityManager testEntityManager;

    private static final String ACCOUNT_NUMBER = "00000000000000000000000";
    private static final Instant CREATED_AT = Instant.parse("2026-11-22T20:45:00.00Z");
    private static final String PASSWORD_HASH = "hash";
    private static final String REQUEST_HASH = "a".repeat(64);

    private Account account;
    private User user;
    private Currency pln;

    @BeforeEach
    void setUp() {
        user = userRepository.saveAndFlush(new User("firstName", "lastName", "sender@example.com", "+48000000000", PASSWORD_HASH, CREATED_AT));
        pln = currencyRepository.findById("PLN").orElseThrow();
        account = accountRepository.saveAndFlush(new Account(ACCOUNT_NUMBER, CREATED_AT, user, pln));
    }

    @Test
    void saveWithSameAccountAndIdempotencyKeyThrowsThrowsDataIntegrityViolationException() {
        depositRepository.saveAndFlush(new Deposit(account, new BigDecimal("1000"), "key", REQUEST_HASH, CREATED_AT));
        Deposit duplicate = new Deposit(account, new BigDecimal("2000"), "key", REQUEST_HASH, CREATED_AT);

        assertThatThrownBy(() -> depositRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("unique_deposits_account_id_idempotency_key");
    }

    @Test
    void findByAccountIdAndIdempotencyKeyReturnsDeposit() {
        Deposit deposit = depositRepository.saveAndFlush(new Deposit(account, new BigDecimal("1000"), "key", REQUEST_HASH, CREATED_AT));
        testEntityManager.clear();

        Deposit foundDeposit = depositRepository.findByAccountIdAndIdempotencyKey(account.getId(), "key").orElseThrow();

        assertThat(foundDeposit.getId()).isEqualTo(deposit.getId());
        assertThat(foundDeposit.getAccount().getId()).isEqualTo(account.getId());
        assertThat(foundDeposit.getIdempotencyKey()).isEqualTo("key");
    }

    @Test
    void findByAccountIdAndIdempotencyKeyWithAnotherAccountIdReturnsEmpty() {
        depositRepository.saveAndFlush(new Deposit(account, new BigDecimal("1000"), "key", REQUEST_HASH, CREATED_AT));
        testEntityManager.clear();

        Optional<Deposit> foundDeposit = depositRepository.findByAccountIdAndIdempotencyKey(Long.MAX_VALUE, "key");

        assertThat(foundDeposit).isEmpty();
    }

    @Test
    void findByAccountIdAndIdempotencyKeyWithAnotherIdempotencyKeyReturnsEmpty() {
        depositRepository.saveAndFlush(new Deposit(account, new BigDecimal("1000"), "key", REQUEST_HASH, CREATED_AT));
        testEntityManager.clear();

        Optional<Deposit> foundDeposit = depositRepository.findByAccountIdAndIdempotencyKey(account.getId(), "another_key");

        assertThat(foundDeposit).isEmpty();
    }
}
