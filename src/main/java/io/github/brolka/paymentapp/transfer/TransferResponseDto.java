package io.github.brolka.paymentapp.transfer;

import java.math.BigDecimal;
import java.time.Instant;

public record TransferResponseDto(
        Long id,
        String receiverPhoneNumber,
        BigDecimal amount,
        String currency,
        String receiverFirstName,
        String receiverLastName,
        String title,
        Instant createdAt
        ) {

    public static TransferResponseDto from(Transfer transfer) {
        return new TransferResponseDto(
                transfer.getId(),
                transfer.getReceiverAccount().getUser().getPhoneNumber(),
                transfer.getAmount(),
                transfer.getCurrency().getCode(),
                transfer.getReceiverAccount().getUser().getFirstName(),
                transfer.getReceiverAccount().getUser().getLastName(),
                transfer.getTitle(),
                transfer.getCreatedAt()
        );
    }
}
