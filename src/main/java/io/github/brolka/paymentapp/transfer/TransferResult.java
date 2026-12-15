package io.github.brolka.paymentapp.transfer;

public record TransferResult(
        Transfer transfer,
        boolean newTransfer
) {
}
