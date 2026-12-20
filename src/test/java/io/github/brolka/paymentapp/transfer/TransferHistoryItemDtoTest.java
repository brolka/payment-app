package io.github.brolka.paymentapp.transfer;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class TransferHistoryItemDtoTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-15T18:45:00.00Z");
    private Transfer transfer;
    private User sender;
    private User receiver;

    @BeforeEach
    void setUp() {
        Currency currencyMock = mock(Currency.class);
        when(currencyMock.getCode()).thenReturn("PLN");
        when(currencyMock.getDefaultDailyLimit()).thenReturn(new BigDecimal("20000"));
        sender = new User("senderFirstName", "senderLastName", "sender@example.com", "+48000000001", "passwordHash", CREATED_AT);
        ReflectionTestUtils.setField(sender, "id", 1L);
        receiver = new User("receiverFirstName", "receiverLastName", "receiver@example.com", "+48000000002", "passwordHash", CREATED_AT);
        ReflectionTestUtils.setField(receiver, "id", 2L);
        Account senderAccount = new Account("00000000000000000000001", CREATED_AT, sender, currencyMock);
        Account receiverAccount = new Account("00000000000000000000002", CREATED_AT, receiver, currencyMock);
        transfer = new Transfer(senderAccount, receiverAccount, new BigDecimal("100"), "Rent", "key", "requestHash", CREATED_AT);
        ReflectionTestUtils.setField(transfer, "id", 10L);
    }

    @Test
    void fromWithSenderIdReturnsSentTransfer() {
        TransferHistoryItemDto sentTransferDto = TransferHistoryItemDto.from(transfer, sender.getId());

        assertThat(sentTransferDto.id()).isEqualTo(transfer.getId());
        assertThat(sentTransferDto.counterpartyFirstName()).isEqualTo(receiver.getFirstName());
        assertThat(sentTransferDto.counterpartyLastName()).isEqualTo(receiver.getLastName());
        assertThat(sentTransferDto.counterpartyPhoneNumber()).isEqualTo(receiver.getPhoneNumber());
        assertThat(sentTransferDto.direction()).isEqualTo(TransferDirection.SENT);
        assertThat(sentTransferDto.amount()).isEqualByComparingTo("100");
        assertThat(sentTransferDto.currency()).isEqualTo("PLN");
        assertThat(sentTransferDto.title()).isEqualTo("Rent");
        assertThat(sentTransferDto.createdAt()).isEqualTo(CREATED_AT);
    }

    @Test
    void fromWithReceiverIdReturnsReceivedTransfer() {
        TransferHistoryItemDto receivedTransferDto = TransferHistoryItemDto.from(transfer, receiver.getId());

        assertThat(receivedTransferDto.id()).isEqualTo(transfer.getId());
        assertThat(receivedTransferDto.counterpartyFirstName()).isEqualTo(sender.getFirstName());
        assertThat(receivedTransferDto.counterpartyLastName()).isEqualTo(sender.getLastName());
        assertThat(receivedTransferDto.counterpartyPhoneNumber()).isEqualTo(sender.getPhoneNumber());
        assertThat(receivedTransferDto.direction()).isEqualTo(TransferDirection.RECEIVED);
        assertThat(receivedTransferDto.amount()).isEqualByComparingTo("100");
        assertThat(receivedTransferDto.currency()).isEqualTo("PLN");
        assertThat(receivedTransferDto.title()).isEqualTo("Rent");
        assertThat(receivedTransferDto.createdAt()).isEqualTo(CREATED_AT);
    }
}
