package io.github.brolka.paymentapp.account;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountResponseDto(
        String accountNumber,
        AccountStatus status,
        BigDecimal balance,
        BigDecimal dailyLimit,
        String currency,
        Instant createdAt
) {

    public static AccountResponseDto from(Account account) {
        return new AccountResponseDto(
                account.getAccountNumber(),
                account.getStatus(),
                account.getBalance(),
                account.getDailyLimit(),
                account.getCurrency().getCode(),
                account.getCreatedAt()
        );
    }
}