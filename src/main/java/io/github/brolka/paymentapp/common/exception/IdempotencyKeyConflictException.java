package io.github.brolka.paymentapp.common.exception;

public class IdempotencyKeyConflictException extends RuntimeException {

    public IdempotencyKeyConflictException() {
        super("Idempotency-Key was already used for a different request.");
    }
}
