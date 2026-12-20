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
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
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
    @Autowired
    private TestEntityManager testEntityManager;

    private static final String SENDER_ACCOUNT_NUMBER = "00000000000000000000000";
    private static final String RECEIVER_ACCOUNT_NUMBER = "00000000000000000000001";
    private static final String RECEIVER_EUR_ACCOUNT_NUMBER = "00000000000000000000002";
    private static final String OTHER_SENDER_ACCOUNT_NUMBER = "00000000000000000000003";
    private static final Instant CREATED_AT = Instant.parse("2026-12-15T18:45:00.00Z");
    private static final Instant FROM = Instant.parse("2026-12-15T00:00:00.00Z");
    private static final Instant TO = Instant.parse("2026-12-16T00:00:00.00Z");
    private static final Instant FIRST_CREATED_AT = FROM.plusSeconds(360);
    private static final Instant SECOND_CREATED_AT = FROM.plusSeconds(540);
    private static final Instant BEFORE_FROM = FROM.minusSeconds(60);
    private static final Instant AFTER_TO = TO.plusSeconds(60);
    private static final String PASSWORD_HASH = "hash";
    private static final String REQUEST_HASH = "a".repeat(64);
    private static final String OTHER_REQUEST_HASH = "b".repeat(64);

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
    void saveWithDuplicateSenderAndIdempotencyKeyThrowsDataIntegrityViolationException() {
        transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("1000"), "Rent", "key", REQUEST_HASH, CREATED_AT));
        Transfer duplicate = new Transfer(senderAccount, receiverAccount, new BigDecimal("2000"), "Rent", "key", REQUEST_HASH, CREATED_AT);

        assertThatThrownBy(() -> transferRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("transfers_sender_account_id_idempotency_key");
    }

    @Test
    void saveWithSameSenderAndReceiverThrowsDataIntegrityViolationException() {
        Transfer transfer = new Transfer(senderAccount, senderAccount, new BigDecimal("1000"), "Rent", "key", REQUEST_HASH, CREATED_AT);

        assertThatThrownBy(() -> transferRepository.saveAndFlush(transfer))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("check_transfers_sender_not_receiver");
    }

    @Test
    void saveWithReceiverInDifferentCurrencyThrowsDataIntegrityViolationException() {
        Account receiverEurAccount = accountRepository.saveAndFlush(new Account(RECEIVER_EUR_ACCOUNT_NUMBER, CREATED_AT, receiver, eur));
        Transfer transfer = new Transfer(senderAccount, receiverEurAccount, new BigDecimal("1000"), "Rent", "key", REQUEST_HASH, CREATED_AT);

        assertThatThrownBy(() -> transferRepository.saveAndFlush(transfer))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("transfers_receiver_account_id_currency_fkey");
    }

    @Test
    void findBySenderAccountIdAndIdempotencyKeyReturnsTransfer() {
        Transfer transfer = new Transfer(senderAccount, receiverAccount, new BigDecimal("100"), "", "key", REQUEST_HASH, CREATED_AT);
        transferRepository.saveAndFlush(transfer);
        testEntityManager.clear();

        Optional<Transfer> transferOpt = transferRepository.findBySenderAccountIdAndIdempotencyKey(senderAccount.getId(), "key");

        assertThat(transferOpt).isPresent();
        assertThat(transferOpt.get().getSenderAccount().getId()).isEqualTo(senderAccount.getId());
        assertThat(transferOpt.get().getIdempotencyKey()).isEqualTo("key");
    }

    @Test
    void findBySenderAccountIdAndIdempotencyKeyWithOtherAccountIdReturnsEmpty() {
        Transfer transfer = new Transfer(senderAccount, receiverAccount, new BigDecimal("100"), "", "key", REQUEST_HASH, CREATED_AT);
        transferRepository.saveAndFlush(transfer);
        testEntityManager.clear();

        Optional<Transfer> transferOpt = transferRepository.findBySenderAccountIdAndIdempotencyKey(Long.MAX_VALUE, "key");

        assertThat(transferOpt).isEmpty();
    }

    @Test
    void findBySenderAccountIdAndIdempotencyKeyWithOtherIdempotencyKeyReturnsEmpty() {
        Transfer firstTransfer = new Transfer(senderAccount, receiverAccount, new BigDecimal("100"), "", "key", REQUEST_HASH, CREATED_AT);
        transferRepository.saveAndFlush(firstTransfer);
        testEntityManager.clear();

        Optional<Transfer> transferOpt = transferRepository.findBySenderAccountIdAndIdempotencyKey(senderAccount.getId(), "otherKey");

        assertThat(transferOpt).isEmpty();
    }

    @Test
    void sumAmountBySenderAccountIdAndCreatedAtBetweenReturnsSumOfMatchingTransfers() {
        saveTwoTransfers();
        testEntityManager.clear();

        BigDecimal transferSum = transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccount.getId(), FROM, TO);

        assertThat(transferSum).isEqualByComparingTo("300");
    }

    @Test
    void sumAmountBySenderAccountIdAndCreatedAtBetweenWithoutTransfersReturnsZero() {
        User otherSender = userRepository.saveAndFlush(new User("otherFirstName", "otherLastName", "otherSender@example.com", "+48000000003", PASSWORD_HASH, CREATED_AT));
        Account otherSenderAccount = accountRepository.saveAndFlush(new Account(OTHER_SENDER_ACCOUNT_NUMBER, CREATED_AT, otherSender, pln));
        transferRepository.saveAndFlush(new Transfer(otherSenderAccount, receiverAccount, new BigDecimal("400"), "", "otherKey", "otherRequestHash", AFTER_TO));
        testEntityManager.clear();

        BigDecimal transferSum = transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(otherSenderAccount.getId(), FROM, TO);

        assertThat(transferSum).isEqualByComparingTo("0");
    }

    @Test
    void sumAmountBySenderAccountIdAndCreatedAtBetweenExcludesTransfersOfOtherSender() {
        saveTwoTransfers();
        User otherSender = userRepository.saveAndFlush(new User("otherFirstName", "otherLastName", "otherSender@example.com", "+48000000003", PASSWORD_HASH, CREATED_AT));
        Account otherSenderAccount = accountRepository.saveAndFlush(new Account(OTHER_SENDER_ACCOUNT_NUMBER, CREATED_AT, otherSender, pln));
        transferRepository.saveAndFlush(new Transfer(otherSenderAccount, receiverAccount, new BigDecimal("400"), "", "otherKey", "otherRequestHash", CREATED_AT));
        testEntityManager.clear();

        BigDecimal transferSum = transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccount.getId(), FROM, TO);

        assertThat(transferSum).isEqualByComparingTo("300");
    }

    @Test
    void sumAmountBySenderAccountIdAndCreatedAtBetweenExcludesReceivedTransfers() {
        saveTwoTransfers();
        transferRepository.saveAndFlush(new Transfer(receiverAccount, senderAccount, new BigDecimal("400"), "", "otherKey", "otherRequestHash", CREATED_AT));
        testEntityManager.clear();

        BigDecimal transferSum = transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccount.getId(), FROM, TO);

        assertThat(transferSum).isEqualByComparingTo("300");
    }

    @Test
    void sumAmountBySenderAccountIdAndCreatedAtBetweenExcludesTransfersBeforeFrom() {
        saveTwoTransfers();
        transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("400"), "", "thirdKey", "thirdRequestHash", BEFORE_FROM));
        testEntityManager.clear();

        BigDecimal transferSum = transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccount.getId(), FROM, TO);

        assertThat(transferSum).isEqualByComparingTo("300");
    }

    @Test
    void sumAmountBySenderAccountIdAndCreatedAtBetweenIncludesTransfersAtFrom() {
        saveTwoTransfers();
        transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("400"), "", "thirdKey", "thirdRequestHash", FROM));
        testEntityManager.clear();

        BigDecimal transferSum = transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccount.getId(), FROM, TO);

        assertThat(transferSum).isEqualByComparingTo("700");
    }

    @Test
    void sumAmountBySenderAccountIdAndCreatedAtBetweenExcludesTransfersAtTo() {
        saveTwoTransfers();
        transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("400"), "", "thirdKey", "thirdRequestHash", TO));
        testEntityManager.clear();

        BigDecimal transferSum = transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccount.getId(), FROM, TO);

        assertThat(transferSum).isEqualByComparingTo("300");
    }

    private void saveTwoTransfers() {
        transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("100"), "", "firstKey", REQUEST_HASH, FIRST_CREATED_AT));
        transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("200"), "", "secondKey", OTHER_REQUEST_HASH, SECOND_CREATED_AT));
    }

    @Test
    void findHistoryByUserIdReturnsSentTransfers() {
        transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("100"), "", "firstKey", REQUEST_HASH, CREATED_AT));
        testEntityManager.clear();

        Pageable pageable = PageRequest.of(0, 4);
        Page<Transfer> transfers = transferRepository.findHistoryByUserId(sender.getId(), pageable);

        assertThat(transfers.getTotalElements()).isEqualTo(1);
        assertThat(transfers.getContent()).extracting(transfer -> transfer.getSenderAccount().getId()).containsOnly(senderAccount.getId());
    }

    @Test
    void findHistoryByUserIdReturnsReceivedTransfers() {
        transferRepository.saveAndFlush(new Transfer(receiverAccount, senderAccount, new BigDecimal("100"), "", "firstKey", REQUEST_HASH, CREATED_AT));
        testEntityManager.clear();

        Pageable pageable = PageRequest.of(0, 4);
        Page<Transfer> transfers = transferRepository.findHistoryByUserId(sender.getId(), pageable);

        assertThat(transfers.getTotalElements()).isEqualTo(1);
        assertThat(transfers.getContent()).extracting(transfer -> transfer.getReceiverAccount().getId()).containsOnly(senderAccount.getId());
    }

    @Test
    void findHistoryByUserIdExcludesTransfersFromOtherUsers() {
        transferRepository.saveAndFlush(new Transfer(receiverAccount, senderAccount, new BigDecimal("100"), "", "firstKey", REQUEST_HASH, CREATED_AT));

        User otherUser = userRepository.saveAndFlush(new User("otherName", "otherName", "other@example.com", "+48000000005", PASSWORD_HASH, CREATED_AT));
        Account otherAccount = accountRepository.saveAndFlush(new Account(OTHER_SENDER_ACCOUNT_NUMBER, CREATED_AT, otherUser, pln));
        transferRepository.saveAndFlush(new Transfer(otherAccount, receiverAccount, new BigDecimal("100"), "", "firstKey", REQUEST_HASH, CREATED_AT));
        testEntityManager.clear();

        Pageable pageable = PageRequest.of(0, 4);
        Page<Transfer> transfers = transferRepository.findHistoryByUserId(sender.getId(), pageable);

        assertThat(transfers.getTotalElements()).isEqualTo(1);
        assertThat(transfers.getContent()).extracting(transfer -> transfer.getReceiverAccount().getId()).containsOnly(senderAccount.getId());
    }

    @Test
    void findHistoryByUserIdReturnsTransfersInDescendingOrderByCreatedAt() {
        transferRepository.saveAndFlush(new Transfer(receiverAccount, senderAccount, new BigDecimal("100"), "", "firstKey", REQUEST_HASH, CREATED_AT));
        transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("200"), "", "firstKey", REQUEST_HASH, FIRST_CREATED_AT));
        transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("300"), "", "otherKey", REQUEST_HASH, SECOND_CREATED_AT));
        testEntityManager.clear();

        Pageable pageable = PageRequest.of(0, 10);
        Page<Transfer> transfers = transferRepository.findHistoryByUserId(sender.getId(), pageable);

        assertThat(transfers.getContent()).hasSize(3);
        assertThat(transfers.getContent()).extracting(transfer -> transfer.getCreatedAt()).containsExactly(CREATED_AT, SECOND_CREATED_AT, FIRST_CREATED_AT);
    }

    @Test
    void findHistoryByUserIdReturnsTransfersInDescendingOrderByIdWhenCreatedAtIsEqual() {
        Transfer first = transferRepository.saveAndFlush(new Transfer(receiverAccount, senderAccount, new BigDecimal("100"), "", "firstKey", REQUEST_HASH, CREATED_AT));
        Transfer second = transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("200"), "", "firstKey", REQUEST_HASH, CREATED_AT));
        Transfer third = transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("300"), "", "otherKey", REQUEST_HASH, CREATED_AT));
        testEntityManager.clear();

        Pageable pageable = PageRequest.of(0, 10);
        Page<Transfer> transfers = transferRepository.findHistoryByUserId(sender.getId(), pageable);

        assertThat(transfers.getContent()).hasSize(3);
        assertThat(transfers.getContent()).extracting(transfer -> transfer.getId()).containsExactly(third.getId(), second.getId(), first.getId());
    }

    @Test
    void findHistoryByUserIdReturnsRequestedPageWithTotals() {
        Transfer first = transferRepository.saveAndFlush(new Transfer(receiverAccount, senderAccount, new BigDecimal("100"), "", "firstKey", REQUEST_HASH, CREATED_AT));
        Transfer second = transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("200"), "", "firstKey", REQUEST_HASH, CREATED_AT));
        Transfer third = transferRepository.saveAndFlush(new Transfer(senderAccount, receiverAccount, new BigDecimal("300"), "", "otherKey", REQUEST_HASH, CREATED_AT));
        testEntityManager.clear();

        Pageable pageable = PageRequest.of(0, 2);
        Page<Transfer> transfers = transferRepository.findHistoryByUserId(sender.getId(), pageable);

        assertThat(transfers.getTotalPages()).isEqualTo(2);
        assertThat(transfers.getTotalElements()).isEqualTo(3);
        assertThat(transfers.getContent()).hasSize(2);
        assertThat(transfers.getContent()).extracting(transfer -> transfer.getId()).containsExactly(third.getId(), second.getId());
    }

    @Test
    void findHistoryByUserIdForUserWithoutTransfersReturnsEmptyPage() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Transfer> transfers = transferRepository.findHistoryByUserId(sender.getId(), pageable);

        assertThat(transfers.getContent()).isEmpty();
        assertThat(transfers.getTotalElements()).isEqualTo(0);
    }
}