package io.github.brolka.paymentapp.account.exception;

import io.github.brolka.paymentapp.common.exception.BusinessRuleViolationException;

import java.math.BigDecimal;

public class DailyLimitAboveMaximumException extends BusinessRuleViolationException {

    public DailyLimitAboveMaximumException(String currencyCode, BigDecimal maxDailyLimit, BigDecimal requestedDailyLimit) {
        super("DAILY_LIMIT_ABOVE_MAXIMUM", "The maximum daily limit for "  + currencyCode + " is " + maxDailyLimit.toPlainString() + ", but was " + requestedDailyLimit.toPlainString() + ".");
    }
}
