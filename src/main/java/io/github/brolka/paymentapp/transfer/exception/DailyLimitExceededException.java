package io.github.brolka.paymentapp.transfer.exception;

import io.github.brolka.paymentapp.common.exception.BusinessRuleViolationException;

import java.math.BigDecimal;

public class DailyLimitExceededException extends BusinessRuleViolationException {
    public DailyLimitExceededException(BigDecimal dailyLimit, String currencyCode, BigDecimal sentToday, BigDecimal transferAmount) {
        super("DAILY_LIMIT_EXCEEDED",
                "Daily limit of " + dailyLimit.stripTrailingZeros().toPlainString() + " " + currencyCode + " exceeded: "
                        + sentToday.stripTrailingZeros().toPlainString() + " " + currencyCode + " already sent today, " +
                        "requested " + transferAmount.stripTrailingZeros().toPlainString() + " " + currencyCode + ".");
    }
}
