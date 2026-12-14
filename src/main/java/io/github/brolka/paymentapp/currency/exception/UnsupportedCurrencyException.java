package io.github.brolka.paymentapp.currency.exception;

import io.github.brolka.paymentapp.common.exception.BusinessRuleViolationException;

public class UnsupportedCurrencyException extends BusinessRuleViolationException {

    public UnsupportedCurrencyException(String currencyCode) {
        super("UNSUPPORTED_CURRENCY", "Currency " + currencyCode + " is not supported.");
    }
}
