package io.github.brolka.paymentapp.account.exception;

import io.github.brolka.paymentapp.common.exception.BusinessRuleViolationException;

import java.math.BigDecimal;

public class DailyLimitNotPositiveException extends BusinessRuleViolationException {

    public DailyLimitNotPositiveException(BigDecimal dailyLimit) {
        super("DAILY_LIMIT_NOT_POSITIVE", "Daily limit must be positive, but was " + dailyLimit.toPlainString() + ".");
    }
}
