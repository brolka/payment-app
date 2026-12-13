package io.github.brolka.paymentapp.account.exception;

import io.github.brolka.paymentapp.common.exception.BusinessRuleViolationException;

import java.math.BigDecimal;

public class TooManyDecimalPlacesException extends BusinessRuleViolationException {

    public TooManyDecimalPlacesException(short fractionDigits, String currencyCode, BigDecimal amount) {
        super("TOO_MANY_DECIMAL_PLACES", "Amount can have at most " + fractionDigits + " decimal places for " + currencyCode + ", but was " + amount.toPlainString() + ".");
    }
}
