package io.github.brolka.paymentapp.auth;

public record LoginResponseDto(
        String accessToken,
        String tokenType,
        long expiresIn
) {
}
