package io.github.brolka.paymentapp.user.exception;

public class PhoneNumberAlreadyTakenException extends RuntimeException {

    public PhoneNumberAlreadyTakenException() {
        super("A user with this phone number already exists.");
    }
}
