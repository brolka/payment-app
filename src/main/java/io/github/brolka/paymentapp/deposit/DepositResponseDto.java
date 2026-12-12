package io.github.brolka.paymentapp.deposit;


import java.math.BigDecimal;
import java.time.Instant;

public record DepositResponseDto(
        String accountNumber,
        BigDecimal amount,
        String currency,
        Instant createdAt
) {

    public static DepositResponseDto from(Deposit deposit) {
        return new DepositResponseDto(
                deposit.getAccount().getAccountNumber(),
                deposit.getAmount(),
                deposit.getAccount().getCurrency().getCode(),
                deposit.getCreatedAt()
        );
    }
}
