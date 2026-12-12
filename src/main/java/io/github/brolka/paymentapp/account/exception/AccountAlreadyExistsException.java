package io.github.brolka.paymentapp.account.exception;

public class AccountAlreadyExistsException extends RuntimeException {

    public AccountAlreadyExistsException(String currency) {
        super("An account in " + currency + " already exists.");
    }
}
