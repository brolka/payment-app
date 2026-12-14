package io.github.brolka.paymentapp.account.exception;

import io.github.brolka.paymentapp.common.exception.BusinessRuleViolationException;

public class InsufficientFundsException extends BusinessRuleViolationException {

    public InsufficientFundsException(String accountNumber) {
        super("INSUFFICIENT_FUNDS", "Insufficient funds on account " + accountNumber + ".");
    }
}
