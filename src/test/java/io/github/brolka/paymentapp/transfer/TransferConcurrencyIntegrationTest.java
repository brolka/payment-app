package io.github.brolka.paymentapp.transfer;

import io.github.brolka.paymentapp.TestcontainersConfiguration;
import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.account.AccountRepository;
import io.github.brolka.paymentapp.account.exception.InsufficientFundsException;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.currency.CurrencyRepository;
import io.github.brolka.paymentapp.user.User;
import io.github.brolka.paymentapp.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "app.jwt.secret=tIvTQ+TKmNxDEKOvMbxv9eNLkkbnMjXxfffbPTZuRUI=")
@Import(TestcontainersConfiguration.class)
public class TransferConcurrencyIntegrationTest {

    private static final Instant CREATED_AT = Instant.now();
    private static final String SENDER_ACCOUNT_NUMBER = "00000000000000000000001";
    private static final String RECEIVER_ACCOUNT_NUMBER = "00000000000000000000002";
    private static final String RECEIVER_PHONE_NUMBER = "+48000000002";
    private static final BigDecimal TRANSFER_AMOUNT = new BigDecimal("200");
    private Account senderAccount;
    private Account receiverAccount;
    private Long senderAccountId;
    private Long receiverAccountId;
    private Long senderId;
    @Autowired
    private TransferService transferService;
    @Autowired
    private TransferRepository transferRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private CurrencyRepository currencyRepository;


    @BeforeEach
    void setUp() {
        User sender = new User("senderFirstName", "senderLastName", "sender@example.com", "+48000000001", "senderHash", CREATED_AT);
        senderId = userRepository.saveAndFlush(sender).getId();
        User receiver = new User("receiverFirstName", "receiverLastName", "receiver@example.com", RECEIVER_PHONE_NUMBER, "receiverHash", CREATED_AT);
        userRepository.saveAndFlush(receiver);
        Currency currency = currencyRepository.findById("PLN").orElseThrow();
        senderAccount = new Account(SENDER_ACCOUNT_NUMBER, CREATED_AT, sender, currency);
        senderAccount.credit(new BigDecimal("1000"));
        senderAccountId = accountRepository.saveAndFlush(senderAccount).getId();
        receiverAccount = new Account(RECEIVER_ACCOUNT_NUMBER, CREATED_AT, receiver, currency);
        receiverAccountId = accountRepository.saveAndFlush(receiverAccount).getId();
    }

    @Test
    void concurrentTransfersFromSameAccountDoNotOverdrawBalance() throws InterruptedException {
        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);

        AtomicInteger successes = new AtomicInteger();
        List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());

        for (int i=0; i < threads; i++) {
            TransferCommand command = new TransferCommand(senderId, "key-"+i, RECEIVER_PHONE_NUMBER, TRANSFER_AMOUNT, "PLN", "concurrent transfer");

            executor.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    transferService.sendTransfer(command);
                    successes.incrementAndGet();
                } catch(Throwable e) {
                    errors.add(e);
                } finally {
                    done.countDown();
                }
            });
        }
        ready.await();
        start.countDown();
        boolean finished = done.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(finished).isTrue();
        assertThat(successes.get()).isEqualTo(5);
        assertThat(errors).hasSize(5).allSatisfy(e -> assertThat(e).isInstanceOf(InsufficientFundsException.class));

        Account senderAfter = accountRepository.findById(senderAccountId).orElseThrow();
        Account receiverAfter = accountRepository.findById(receiverAccountId).orElseThrow();
        assertThat(senderAfter.getBalance()).isEqualByComparingTo("0");
        assertThat(receiverAfter.getBalance()).isEqualByComparingTo("1000");
        assertThat(transferRepository.count()).isEqualTo(5);
    }

    // TODO: Add a test for crossed transfers (A->B and B->A at the same time) to verify that locking accounts in ascending ID order prevents deadlocks.
    @Test
    @Disabled("TODO: crossed transfers A <-> B must not deadlock (locking in ascending ID order)")
    void crossedTransfersBetweenTwoAccountsDoNotDeadlock() {
    }

    @AfterEach
    void tearDown() {
        transferRepository.deleteAllInBatch();
        accountRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }
}
