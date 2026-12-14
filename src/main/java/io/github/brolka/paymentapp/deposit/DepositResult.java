package io.github.brolka.paymentapp.deposit;

public record DepositResult(
        Deposit deposit,
        boolean newDeposit
) {
}
