package io.github.brolka.paymentapp.transfer;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.user.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class TransferHistoryServiceTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-15T18:45:00Z");

    @Mock
    private TransferRepository transferRepository;

    @InjectMocks
    private TransferHistoryService transferHistoryService;

    @Test
    void getTransferHistoryPassesRequestedPageToRepositoryAndMapsTransfers() {
        Currency currency = mock(Currency.class);
        when(currency.getCode()).thenReturn("PLN");
        when(currency.getDefaultDailyLimit()).thenReturn(new BigDecimal("20000"));

        User sender = new User("senderFirstName", "senderLastName", "sender@example.com", "+48000000001", "hash", CREATED_AT);
        ReflectionTestUtils.setField(sender, "id", 1L);
        User receiver = new User("receiverFirstName", "receiverLastName", "receiver@example.com", "+48000000002", "hash", CREATED_AT);
        ReflectionTestUtils.setField(receiver, "id", 2L);
        Account senderAccount = new Account("00000000000000000000001", CREATED_AT, sender, currency);
        Account receiverAccount = new Account("00000000000000000000002", CREATED_AT, receiver, currency);
        Transfer transfer = new Transfer(senderAccount, receiverAccount, new BigDecimal("100"), "Rent", "key", "requestHash", CREATED_AT);
        ReflectionTestUtils.setField(transfer, "id", 10L);

        Pageable expectedPageable = PageRequest.of(1, 5);
        when(transferRepository.findHistoryByUserId(1L, expectedPageable)).thenReturn(new PageImpl<>(List.of(transfer), expectedPageable, 6));

        Page<TransferHistoryItemDto> result = transferHistoryService.getTransferHistory(1L, 1, 5);

        assertThat(result.getContent()).hasSize(1);
        TransferHistoryItemDto item = result.getContent().getFirst();
        assertThat(item.id()).isEqualTo(10L);
        assertThat(item.direction()).isEqualTo(TransferDirection.SENT);
        assertThat(item.counterpartyFirstName()).isEqualTo("receiverFirstName");
        assertThat(result.getTotalElements()).isEqualTo(6);
        assertThat(result.getNumber()).isEqualTo(1);
    }

}
