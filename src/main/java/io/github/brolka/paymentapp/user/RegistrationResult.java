package io.github.brolka.paymentapp.user;

import io.github.brolka.paymentapp.account.Account;

public record RegistrationResult(
        User user,
        Account account
) {
}
