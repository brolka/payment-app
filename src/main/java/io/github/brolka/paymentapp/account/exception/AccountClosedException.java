package io.github.brolka.paymentapp.account.exception;

import io.github.brolka.paymentapp.common.exception.BusinessRuleViolationException;

public class AccountClosedException extends BusinessRuleViolationException {

    public AccountClosedException(String accountNumber) {
        super("ACCOUNT_CLOSED", "Account " + accountNumber + " is closed.");
    }
}
