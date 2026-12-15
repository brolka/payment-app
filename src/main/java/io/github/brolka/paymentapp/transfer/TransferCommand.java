package io.github.brolka.paymentapp.transfer;

import java.math.BigDecimal;

public record TransferCommand(
        Long userId,
        String idempotencyKey,
        String phoneNumber,
        BigDecimal amount,
        String currency,
        String title
) {
}
