package io.github.brolka.paymentapp.user.exception;

public class EmailAlreadyTakenException extends RuntimeException {

    public EmailAlreadyTakenException() {
        super("A user with this email already exists.");
    }
}
