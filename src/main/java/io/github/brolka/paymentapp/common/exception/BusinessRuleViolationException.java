package io.github.brolka.paymentapp.common.exception;

public abstract class BusinessRuleViolationException extends RuntimeException {

    private final String errorCode;

    protected BusinessRuleViolationException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
