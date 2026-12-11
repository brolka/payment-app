package io.github.brolka.paymentapp.account;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.account")
public record AccountProperties(
        @NotNull
        @Pattern(regexp = "\\d{8}", message = "must be exactly 8 digits")
        String bankCode,
        @NotNull
        @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter currency code, e.g. PLN")
        String defaultCurrency
) {
}
