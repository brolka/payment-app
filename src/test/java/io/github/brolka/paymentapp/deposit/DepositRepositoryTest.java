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
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.Instant;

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
    void saveWithSameAccountAndIdempotencyKeyThrowsException() {
        depositRepository.saveAndFlush(new Deposit(account, new BigDecimal("1000"), "key", REQUEST_HASH, CREATED_AT));
        Deposit duplicate = new Deposit(account, new BigDecimal("2000"), "key", REQUEST_HASH, CREATED_AT);

        assertThatThrownBy(() -> depositRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("deposits_account_id_idempotency_key_key");
    }
}
