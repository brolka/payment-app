package io.github.brolka.paymentapp.account.exception;

import io.github.brolka.paymentapp.common.exception.BusinessRuleViolationException;

public class AccountBalanceNotZeroException extends BusinessRuleViolationException {

    public AccountBalanceNotZeroException(String accountNumber) {
        super("ACCOUNT_BALANCE_NOT_ZERO", "Account " + accountNumber + " has a non-zero balance and cannot be closed.");
    }
}
