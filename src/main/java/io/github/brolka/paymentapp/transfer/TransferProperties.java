package io.github.brolka.paymentapp.transfer;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.ZoneId;

@Validated
@ConfigurationProperties(prefix = "app.transfer")
public record TransferProperties(
        @NotNull
        ZoneId timeZone
) {
}
