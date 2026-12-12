package io.github.brolka.paymentapp.account;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record OpenAccountRequestDto(
        @NotNull
        @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter currency code, e.g. PLN")
        String currency
) {
}
