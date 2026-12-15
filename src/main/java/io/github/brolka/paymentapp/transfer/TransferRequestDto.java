package io.github.brolka.paymentapp.transfer;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record TransferRequestDto(
        @NotNull
        @Positive
        BigDecimal amount,
        @NotBlank
        String currency,
        @Size(max = 35)
        String title,
        @NotNull
        @Pattern(regexp = "^\\+[1-9]\\d{1,14}$", message = "must be in E.164 format, e.g. +48123456789")
        String receiverPhone
) {
}
