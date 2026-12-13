package io.github.brolka.paymentapp.account.exception;

import io.github.brolka.paymentapp.common.exception.BusinessRuleViolationException;

import java.math.BigDecimal;

public class AmountNotPositiveException extends BusinessRuleViolationException {
    public AmountNotPositiveException(BigDecimal amount) {
        super("AMOUNT_NOT_POSITIVE", "Amount must be positive, but was " + amount.toPlainString() + ".");
    }
}
