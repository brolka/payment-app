package io.github.brolka.paymentapp.account;

import io.github.brolka.paymentapp.TestcontainersConfiguration;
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

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(TestcontainersConfiguration.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AccountRepositoryTest {
    
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private CurrencyRepository currencyRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private TestEntityManager testEntityManager;

    private static final String ACCOUNT_NUMBER = "00000000000000000000000";
    private static final String OTHER_ACCOUNT_NUMBER = "00000000000000000000001";
    private static final Instant CREATED_AT = Instant.parse("2026-11-22T20:45:00.00Z");
    private static final String PASSWORD_HASH = "hash";


    private User user;
    private Currency pln;
    private Currency eur;

    
    @BeforeEach
    void setUp() {
        user = userRepository.saveAndFlush(new User("firstName", "lastName", "firstLastName@example.com", "+48000000001", PASSWORD_HASH, CREATED_AT));
        pln = currencyRepository.findById("PLN").orElseThrow();
        eur = currencyRepository.findById("EUR").orElseThrow();
    }

    @Test
    void savedAccountCanBeFoundById() {
        Account saved = accountRepository.saveAndFlush(new Account(ACCOUNT_NUMBER, CREATED_AT, user, pln));
        testEntityManager.clear();

        Account found = accountRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getAccountNumber()).isEqualTo(ACCOUNT_NUMBER);
        assertThat(found.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(found.getBalance()).isEqualByComparingTo("0");
        assertThat(found.getDailyLimit()).isEqualByComparingTo("20000");
        assertThat(found.getCurrency().getCode()).isEqualTo("PLN");
        assertThat(found.getUser().getId()).isEqualTo(user.getId());
        assertThat(found.getCreatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    void saveWithDuplicateAccountNumberThrowsException() {
        accountRepository.saveAndFlush(new Account(ACCOUNT_NUMBER, CREATED_AT, user, pln));
        Account duplicate = new Account(ACCOUNT_NUMBER, CREATED_AT, user, eur);

        assertThatThrownBy(() -> accountRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("unique_accounts_account_number");

    }

    @Test
    void saveWithDuplicateUserAndCurrencyThrowsException() {
        accountRepository.saveAndFlush(new Account(ACCOUNT_NUMBER, CREATED_AT, user, pln));
        Account duplicate = new Account(OTHER_ACCOUNT_NUMBER, CREATED_AT, user, pln);

        assertThatThrownBy(() -> accountRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("unique_accounts_user_id_currency");
    }
}
