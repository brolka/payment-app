package io.github.brolka.paymentapp.common;

public record FieldErrorDto(
        String field,
        String message
) {
}
