package io.github.brolka.paymentapp.transfer;

import io.github.brolka.paymentapp.user.User;

import java.math.BigDecimal;
import java.time.Instant;

public record TransferHistoryItemDto(
        Long id,
        TransferDirection direction,
        String counterpartyFirstName,
        String counterpartyLastName,
        String counterpartyPhoneNumber,
        BigDecimal amount,
        String currency,
        String title,
        Instant createdAt
) {
    public static TransferHistoryItemDto from(Transfer transfer, Long currentUserId) {
        boolean sent = currentUserId.equals(transfer.getSenderAccount().getUser().getId());
        User counterparty = sent ? transfer.getReceiverAccount().getUser() : transfer.getSenderAccount().getUser();
        TransferDirection direction = sent ? TransferDirection.SENT : TransferDirection.RECEIVED;

        return new TransferHistoryItemDto(
                transfer.getId(),
                direction,
                counterparty.getFirstName(),
                counterparty.getLastName(),
                counterparty.getPhoneNumber(),
                transfer.getAmount(),
                transfer.getCurrency().getCode(),
                transfer.getTitle(),
                transfer.getCreatedAt()
        );
    }
}
