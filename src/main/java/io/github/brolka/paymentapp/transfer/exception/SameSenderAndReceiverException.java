package io.github.brolka.paymentapp.transfer.exception;

import io.github.brolka.paymentapp.common.exception.BusinessRuleViolationException;

public class SameSenderAndReceiverException extends BusinessRuleViolationException {

    public SameSenderAndReceiverException() {
        super("SAME_SENDER_AND_RECEIVER", "A transfer cannot be sent to your own account.");
    }
}
