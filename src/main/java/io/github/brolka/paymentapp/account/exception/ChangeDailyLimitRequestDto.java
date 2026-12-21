package io.github.brolka.paymentapp.account.exception;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record ChangeDailyLimitRequestDto(
        @NotNull
        @Positive
        BigDecimal dailyLimit
) {
}
