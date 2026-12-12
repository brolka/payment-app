package io.github.brolka.paymentapp.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequestDto(
        @NotBlank
        @Size(max = 50)
        String firstName,
        @NotBlank
        @Size(max = 50)
        String lastName,
        @NotBlank
        @Size(max = 255)
        @Email
        String email,
        @NotBlank
        @Size(max = 16)
        @Pattern(regexp = "^\\+[1-9]\\d{1,14}$", message = "must be in E.164 format, e.g. +48123456789")
        String phoneNumber,
        @NotBlank
        @Size(min = 8, max = 72)
        String password,
        @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter currency code, e.g. PLN")
        String currency
) {}



