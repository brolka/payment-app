package io.github.brolka.paymentapp.transfer;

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
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TransferRepositoryTest {

    @Autowired
    private TransferRepository transferRepository;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private CurrencyRepository currencyRepository;
    @Autowired
    private UserRepository userRepository;

    private static final String SENDER_ACCOUNT_NUMBER = "00000000000000000000000";
    private static final String RECEIVER_ACCOUNT_NUMBER = "00000000000000000000001";
    private static final String RECEIVER_EUR_ACCOUNT_NUMBER = "00000000000000000000002";
    private static final Instant CREATED_AT = Instant.parse("2026-11-22T20:45:00.00Z");
    private static final String PASSWORD_HASH = "hash";
    private static final String REQUEST_HASH = "a".repeat(64);

    private User sender;
    private User receiver;
    private Currency pln;
    private Currency eur;
    private Account senderAccount;
    private Account receiverAccount;

    @BeforeEach
    void setUp() {
        sender = userRepository.saveAndFlush(new User("firstName", "lastName", "sender@example.com", "+48000000000", PASSWORD_HASH, CREATED_AT));
        receiver = userRepository.saveAndFlush(new User("firstName", "lastName", "receiverName@example.com", "+48000000001", PASSWORD_HASH, CREATED_AT));
        pln = currencyRepository.findById("PLN").orElseThrow();
        eur = currencyRepository.findById("EUR").orElseThrow();
        senderAccount = accountRepository.saveAndFlush(new Account(SENDER_ACCOUNT_NUMBER, CREATED_AT, sender, pln));
        receiverAccount = accountRepository.saveAndFlush(new Account(RECEIVER_ACCOUNT_NUMBER, CREATED_AT, receiver, pln));
    }

    @Test
    void saveWithDuplicateSenderAndIdempotencyKeyThrowsException() {
        transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("1000"), "Rent", "key", REQUEST_HASH, CREATED_AT));
        Transfer duplicate = new Transfer(senderAccount, receiverAccount, new BigDecimal("2000"), "Rent", "key", REQUEST_HASH, CREATED_AT);

        assertThatThrownBy(() -> transferRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("transfers_sender_account_id_idempotency_key_key");
    }

    @Test
    void saveWithSameSenderAndReceiverThrowsException() {
        Transfer transfer = new Transfer(senderAccount, senderAccount, new BigDecimal("1000"), "Rent", "key", REQUEST_HASH, CREATED_AT);

        assertThatThrownBy(() -> transferRepository.saveAndFlush(transfer))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("check_transfers_sender_not_receiver");
    }

    @Test
    void saveWithReceiverInDifferentCurrencyThrowsException() {
        Account receiverEurAccount = accountRepository.saveAndFlush(new Account(RECEIVER_EUR_ACCOUNT_NUMBER, CREATED_AT, receiver, eur));
        Transfer transfer = new Transfer(senderAccount, receiverEurAccount, new BigDecimal("1000"), "Rent", "key", REQUEST_HASH, CREATED_AT);

        assertThatThrownBy(() -> transferRepository.saveAndFlush(transfer))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("transfers_receiver_account_id_currency_fkey");
    }
}
