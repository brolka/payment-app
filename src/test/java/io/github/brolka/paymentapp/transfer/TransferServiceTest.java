package io.github.brolka.paymentapp.transfer;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.account.AccountRepository;
import io.github.brolka.paymentapp.account.exception.AccountNotFoundException;
import io.github.brolka.paymentapp.common.RequestHasher;
import io.github.brolka.paymentapp.common.exception.IdempotencyKeyConflictException;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.transfer.exception.DailyLimitExceededException;
import io.github.brolka.paymentapp.transfer.exception.SameSenderAndReceiverException;
import io.github.brolka.paymentapp.user.User;
import io.github.brolka.paymentapp.user.UserRepository;
import io.github.brolka.paymentapp.user.exception.UserNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class TransferServiceTest {

    private static final String ACCOUNT_NUMBER = "00000000000000000000001";
    private static final String OTHER_ACCOUNT_NUMBER = "00000000000000000000002";
    private static final String PASSWORD_HASH = "hash";
    private static final Instant NOW = Instant.parse("2026-12-15T18:45:00.00Z");
    private static final Instant START_DATE = Instant.parse("2026-12-14T23:00:00.00Z");
    private static final Instant END_DATE = Instant.parse("2026-12-15T23:00:00.00Z");
    private final String senderPhoneNumber = "+48000000001";
    private final String receiverPhoneNumber = "+48000000002";
    private User sender;
    private User receiver;
    private final long senderAccountId = 11L;
    private final long receiverAccountId = 21L;
    private Account senderAccount;
    private Account receiverAccount;


    @Mock
    private AccountRepository accountRepository;
    @Mock
    private UserRepository userRepository;

    @Mock
    private TransferRepository transferRepository;
    private TransferProperties transferProperties;
    private TransferService transferService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

        Currency currency = mock(Currency.class);
        lenient().when(currency.getCode()).thenReturn("PLN");
        lenient().when(currency.getDefaultDailyLimit()).thenReturn(new BigDecimal("20000"));
        lenient().when(currency.getFractionDigits()).thenReturn((short) 2);

        transferProperties = new TransferProperties(ZoneId.of("Europe/Warsaw"));

        sender = new User("senderFirstName", "senderLastName", "sender@example.com", senderPhoneNumber, PASSWORD_HASH, NOW);
        receiver = new User("receiverFirstName", "receiverLastName", "receiver@example.com", receiverPhoneNumber, PASSWORD_HASH, NOW);
        ReflectionTestUtils.setField(sender, "id", 1L);
        ReflectionTestUtils.setField(receiver, "id", 2L);

        senderAccount = new Account(ACCOUNT_NUMBER, NOW, sender, currency);
        ReflectionTestUtils.setField(senderAccount, "id", senderAccountId);

        receiverAccount = new Account(OTHER_ACCOUNT_NUMBER, NOW, receiver, currency);
        ReflectionTestUtils.setField(receiverAccount, "id", receiverAccountId);

        transferService = new TransferService(transferRepository, userRepository, accountRepository, clock, transferProperties);
    }

    @Test
    void sendTransferWithValidDataCreatesTransferAndChangesBalances() {
        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(senderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.of(receiver));
        when(accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), "PLN")).thenReturn(Optional.of(receiverAccountId));
        when(accountRepository.findForUpdateById(senderAccountId)).thenReturn(Optional.of(senderAccount));
        when(accountRepository.findForUpdateById(receiverAccountId)).thenReturn(Optional.of(receiverAccount));
        when(transferRepository.findBySenderAccountIdAndIdempotencyKey(senderAccountId, "key")).thenReturn(Optional.empty());
        when(transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccountId, START_DATE, END_DATE)).thenReturn(new BigDecimal("1000"));
        senderAccount.credit(new BigDecimal("5000"));

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000"), "PLN", "");

        TransferResult transferResult = transferService.sendTransfer(transferCommand);

        assertThat(transferResult.newTransfer()).isTrue();
        assertThat(transferResult.transfer().getIdempotencyKey()).isEqualTo("key");
        assertThat(transferResult.transfer().getAmount()).isEqualByComparingTo("2000");
        assertThat(transferResult.transfer().getCurrency().getCode()).isEqualTo("PLN");
        assertThat(transferResult.transfer().getCreatedAt()).isEqualTo(NOW);
        assertThat(transferResult.transfer().getSenderAccount()).isSameAs(senderAccount);
        assertThat(transferResult.transfer().getReceiverAccount()).isSameAs(receiverAccount);
        assertThat(transferResult.transfer().getReceiverAccount().getBalance()).isEqualByComparingTo("2000");
        assertThat(transferResult.transfer().getSenderAccount().getBalance()).isEqualByComparingTo("3000");

        verify(transferRepository).saveAndFlush(any());
    }

    @Test
    void sendTransferWithoutSenderAccountInRequestCurrencyThrowsAccountNotFoundException() {
        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.empty());

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000"), "PLN", "");

        assertThatThrownBy(() -> transferService.sendTransfer(transferCommand))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessage("Account not found.");

        verifyNoInteractions(userRepository, transferRepository);
        verify(accountRepository, never()).findForUpdateById(any());
    }

    @Test
    void sendTransferToNonExistentReceiverThrowsUserNotFoundException() {
        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(senderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.empty());

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000"), "PLN", "");

        assertThatThrownBy(() -> transferService.sendTransfer(transferCommand))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessage("User not found.");

        verifyNoInteractions(transferRepository);
        verify(accountRepository, never()).findForUpdateById(any());
    }

    @Test
    void sendTransferWithoutReceiverAccountInRequestCurrencyThrowsAccountNotFoundException() {
        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(senderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.of(receiver));
        when(accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), "PLN")).thenReturn(Optional.empty());

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000"), "PLN", "");

        assertThatThrownBy(() -> transferService.sendTransfer(transferCommand))
                .isInstanceOf(AccountNotFoundException.class)
                .hasMessage("Account not found.");

        verifyNoInteractions(transferRepository);
        verify(accountRepository, never()).findForUpdateById(any());
    }

    @Test
    void sendTransferToOwnAccountThrowsSameSenderAndReceiverException() {
        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(senderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.of(sender));

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000"), "PLN", "");

        assertThatThrownBy(() -> transferService.sendTransfer(transferCommand))
                .isInstanceOf(SameSenderAndReceiverException.class)
                .hasMessage("A transfer cannot be sent to your own account.");

        verifyNoInteractions(transferRepository);
        verify(accountRepository, never()).findForUpdateById(any());
    }

    @Test
    void sendTransferWithSenderAccountIdLowerLocksSenderAccountFirst() {
        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(senderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.of(receiver));
        when(accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), "PLN")).thenReturn(Optional.of(receiverAccountId));
        when(accountRepository.findForUpdateById(senderAccountId)).thenReturn(Optional.of(senderAccount));
        when(accountRepository.findForUpdateById(receiverAccountId)).thenReturn(Optional.of(receiverAccount));
        when(transferRepository.findBySenderAccountIdAndIdempotencyKey(senderAccountId, "key")).thenReturn(Optional.empty());
        when(transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccountId, START_DATE, END_DATE)).thenReturn(BigDecimal.ZERO);
        senderAccount.credit(new BigDecimal("5000"));

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000"), "PLN", "");

        transferService.sendTransfer(transferCommand);

        InOrder inOrder = inOrder(accountRepository);
        inOrder.verify(accountRepository).findForUpdateById(senderAccountId);
        inOrder.verify(accountRepository).findForUpdateById(receiverAccountId);
    }

    @Test
    void sendTransferWithSenderAccountIdHigherLocksReceiverAccountFirst() {
        Long higherSenderAccountId = 31L;

        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(higherSenderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.of(receiver));
        when(accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), "PLN")).thenReturn(Optional.of(receiverAccountId));
        when(accountRepository.findForUpdateById(higherSenderAccountId)).thenReturn(Optional.of(senderAccount));
        when(accountRepository.findForUpdateById(receiverAccountId)).thenReturn(Optional.of(receiverAccount));
        when(transferRepository.findBySenderAccountIdAndIdempotencyKey(higherSenderAccountId, "key")).thenReturn(Optional.empty());
        when(transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(higherSenderAccountId, START_DATE, END_DATE)).thenReturn(BigDecimal.ZERO);
        senderAccount.credit(new BigDecimal("5000"));

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000"), "PLN", "");

        transferService.sendTransfer(transferCommand);

        InOrder inOrder = inOrder(accountRepository);
        inOrder.verify(accountRepository).findForUpdateById(receiverAccountId);
        inOrder.verify(accountRepository).findForUpdateById(higherSenderAccountId);
    }

    @Test
    void sendTransferWithSameIdempotencyKeyAndRequestReturnsExistingTransfer() {
        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(senderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.of(receiver));
        when(accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), "PLN")).thenReturn(Optional.of(receiverAccountId));
        when(accountRepository.findForUpdateById(senderAccountId)).thenReturn(Optional.of(senderAccount));
        when(accountRepository.findForUpdateById(receiverAccountId)).thenReturn(Optional.of(receiverAccount));
        senderAccount.credit(new BigDecimal("5000"));

        String requestHash = RequestHasher.hashFields(receiverPhoneNumber, "2000", "");
        Transfer transfer = new Transfer(senderAccount, receiverAccount, new BigDecimal("2000"), "", "key", requestHash, NOW);
        when(transferRepository.findBySenderAccountIdAndIdempotencyKey(senderAccountId, "key")).thenReturn(Optional.of(transfer));

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000"), "PLN", "");

        TransferResult transferResult = transferService.sendTransfer(transferCommand);

        assertThat(transferResult.transfer()).isSameAs(transfer);
        assertThat(transferResult.newTransfer()).isFalse();
        assertThat(senderAccount.getBalance()).isEqualByComparingTo("5000");
        assertThat(receiverAccount.getBalance()).isEqualByComparingTo("0");

        verify(transferRepository, never()).saveAndFlush(any());
        verify(transferRepository, never()).sumAmountBySenderAccountIdAndCreatedAtBetween(any(), any(), any());
    }

    @Test
    void sendTransferWithSameIdempotencyKeyAndDifferentRequestThrowsIdempotencyKeyConflictException() {
        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(senderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.of(receiver));
        when(accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), "PLN")).thenReturn(Optional.of(receiverAccountId));
        when(accountRepository.findForUpdateById(senderAccountId)).thenReturn(Optional.of(senderAccount));
        when(accountRepository.findForUpdateById(receiverAccountId)).thenReturn(Optional.of(receiverAccount));
        senderAccount.credit(new BigDecimal("5000"));

        String requestHash = RequestHasher.hashFields(receiverPhoneNumber, "2000", "");
        Transfer transfer = new Transfer(senderAccount, receiverAccount, new BigDecimal("2000"), "", "key", requestHash, NOW);
        when(transferRepository.findBySenderAccountIdAndIdempotencyKey(senderAccountId, "key")).thenReturn(Optional.of(transfer));

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("3000"), "PLN", "");

        assertThatThrownBy(() -> transferService.sendTransfer(transferCommand))
                .isInstanceOf(IdempotencyKeyConflictException.class)
                .hasMessage("Idempotency-Key was already used for a different request.");

        assertThat(senderAccount.getBalance()).isEqualByComparingTo("5000");
        assertThat(receiverAccount.getBalance()).isEqualByComparingTo("0");

        verify(transferRepository, never()).saveAndFlush(any());
        verify(transferRepository, never()).sumAmountBySenderAccountIdAndCreatedAtBetween(any(), any(), any());
    }

    @Test
    void sendTransferExceedingDailyLimitThrowsDailyLimitExceededException() {
        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(senderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.of(receiver));
        when(accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), "PLN")).thenReturn(Optional.of(receiverAccountId));
        when(accountRepository.findForUpdateById(senderAccountId)).thenReturn(Optional.of(senderAccount));
        when(accountRepository.findForUpdateById(receiverAccountId)).thenReturn(Optional.of(receiverAccount));
        when(transferRepository.findBySenderAccountIdAndIdempotencyKey(senderAccountId, "key")).thenReturn(Optional.empty());
        when(transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccountId, START_DATE, END_DATE)).thenReturn(new BigDecimal("19000"));
        senderAccount.credit(new BigDecimal("5000"));

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000"), "PLN", "");

        assertThatThrownBy(() -> transferService.sendTransfer(transferCommand))
                .isInstanceOf(DailyLimitExceededException.class)
                .hasMessage("Daily limit of 20000 PLN exceeded: 19000 PLN already sent today, requested 2000 PLN.");

        assertThat(senderAccount.getBalance()).isEqualByComparingTo("5000");
        assertThat(receiverAccount.getBalance()).isEqualByComparingTo("0");

        verify(transferRepository, never()).saveAndFlush(any());
    }

    @Test
    void sendTransferReachingDailyLimitExactlyCreatesTransfer() {
        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(senderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.of(receiver));
        when(accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), "PLN")).thenReturn(Optional.of(receiverAccountId));
        when(accountRepository.findForUpdateById(senderAccountId)).thenReturn(Optional.of(senderAccount));
        when(accountRepository.findForUpdateById(receiverAccountId)).thenReturn(Optional.of(receiverAccount));
        when(transferRepository.findBySenderAccountIdAndIdempotencyKey(senderAccountId, "key")).thenReturn(Optional.empty());
        when(transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccountId, START_DATE, END_DATE)).thenReturn(new BigDecimal("18000"));
        senderAccount.credit(new BigDecimal("5000"));

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000"), "PLN", "");

        TransferResult transferResult = transferService.sendTransfer(transferCommand);

        assertThat(transferResult.newTransfer()).isTrue();
        assertThat(transferResult.transfer().getIdempotencyKey()).isEqualTo("key");
        assertThat(transferResult.transfer().getAmount()).isEqualByComparingTo("2000");
        assertThat(transferResult.transfer().getCurrency().getCode()).isEqualTo("PLN");
        assertThat(transferResult.transfer().getSenderAccount()).isSameAs(senderAccount);
        assertThat(transferResult.transfer().getReceiverAccount()).isSameAs(receiverAccount);
        assertThat(transferResult.transfer().getReceiverAccount().getBalance()).isEqualByComparingTo("2000");
        assertThat(transferResult.transfer().getSenderAccount().getBalance()).isEqualByComparingTo("3000");

        verify(transferRepository).saveAndFlush(any());
    }

    @Test
    void sendTransferAfterMidnightInWarsawSumsTransfersOfWarsawDay() {
        Instant startOfWarsawDay = Instant.parse("2026-12-15T23:00:00Z");
        Instant endOfWarsawDay = Instant.parse("2026-12-16T23:00:00Z");
        Instant afterMidnightInWarsaw = Instant.parse("2026-12-15T23:30:00Z");

        Clock clock = Clock.fixed(afterMidnightInWarsaw, ZoneOffset.UTC);
        TransferService transferServiceAfterMidnight = new TransferService(transferRepository, userRepository, accountRepository, clock, transferProperties);

        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(senderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.of(receiver));
        when(accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), "PLN")).thenReturn(Optional.of(receiverAccountId));
        when(accountRepository.findForUpdateById(senderAccountId)).thenReturn(Optional.of(senderAccount));
        when(accountRepository.findForUpdateById(receiverAccountId)).thenReturn(Optional.of(receiverAccount));
        when(transferRepository.findBySenderAccountIdAndIdempotencyKey(senderAccountId, "key")).thenReturn(Optional.empty());
        when(transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccountId, startOfWarsawDay, endOfWarsawDay)).thenReturn(BigDecimal.ZERO);
        senderAccount.credit(new BigDecimal("5000"));

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000"), "PLN", "");

        TransferResult transferResult = transferServiceAfterMidnight.sendTransfer(transferCommand);

        assertThat(transferResult.newTransfer()).isTrue();
        verify(transferRepository).sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccountId, startOfWarsawDay, endOfWarsawDay);
    }

    @Test
    void sendTransferWithSameIdempotencyKeyAndAmountWithTrailingZerosReturnsExistingTransfer() {
        when(accountRepository.findIdByUserIdAndCurrencyCode(sender.getId(), "PLN")).thenReturn(Optional.of(senderAccountId));
        when(userRepository.findByPhoneNumber(receiverPhoneNumber)).thenReturn(Optional.of(receiver));
        when(accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), "PLN")).thenReturn(Optional.of(receiverAccountId));
        when(accountRepository.findForUpdateById(senderAccountId)).thenReturn(Optional.of(senderAccount));
        when(accountRepository.findForUpdateById(receiverAccountId)).thenReturn(Optional.of(receiverAccount));
        senderAccount.credit(new BigDecimal("5000"));

        String requestHash = RequestHasher.hashFields(receiverPhoneNumber, "2000", "");
        Transfer transfer = new Transfer(senderAccount, receiverAccount, new BigDecimal("2000"), "", "key", requestHash, NOW);
        when(transferRepository.findBySenderAccountIdAndIdempotencyKey(senderAccountId, "key")).thenReturn(Optional.of(transfer));

        TransferCommand transferCommand = new TransferCommand(sender.getId(), "key", receiverPhoneNumber, new BigDecimal("2000.000"), "PLN", "");

        TransferResult transferResult = transferService.sendTransfer(transferCommand);

        assertThat(transferResult.transfer()).isSameAs(transfer);
        assertThat(transferResult.newTransfer()).isFalse();
        assertThat(senderAccount.getBalance()).isEqualByComparingTo("5000");
        assertThat(receiverAccount.getBalance()).isEqualByComparingTo("0");

        verify(transferRepository, never()).saveAndFlush(any());
        verify(transferRepository, never()).sumAmountBySenderAccountIdAndCreatedAtBetween(any(), any(), any());
    }
}
