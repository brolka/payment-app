package io.github.brolka.paymentapp.transfer;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.account.AccountRepository;
import io.github.brolka.paymentapp.account.exception.AccountNotFoundException;
import io.github.brolka.paymentapp.common.RequestHasher;
import io.github.brolka.paymentapp.common.exception.IdempotencyKeyConflictException;
import io.github.brolka.paymentapp.transfer.exception.DailyLimitExceededException;
import io.github.brolka.paymentapp.transfer.exception.SameSenderAndReceiverException;
import io.github.brolka.paymentapp.user.User;
import io.github.brolka.paymentapp.user.UserRepository;
import io.github.brolka.paymentapp.user.exception.UserNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

@Service
public class TransferService {

    private final TransferRepository transferRepository;
    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final Clock clock;
    private final TransferProperties transferProperties;

    public TransferService(TransferRepository transferRepository, UserRepository userRepository, AccountRepository accountRepository, Clock clock, TransferProperties transferProperties) {
        this.transferRepository = transferRepository;
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.clock = clock;
        this.transferProperties = transferProperties;
    }

    @Transactional
    public TransferResult sendTransfer(TransferCommand transferCommand) {
        Long senderId = transferCommand.userId();
        String receiverPhoneNumber = transferCommand.phoneNumber();
        BigDecimal transferAmount = transferCommand.amount();
        String transferCurrency = transferCommand.currency();
        String idempotencyKey = transferCommand.idempotencyKey();
        String transferTitle = transferCommand.title();

        Long senderAccountId = accountRepository.findIdByUserIdAndCurrencyCode(senderId, transferCurrency).orElseThrow(() -> new AccountNotFoundException());
        User receiver = userRepository.findByPhoneNumber(receiverPhoneNumber).orElseThrow(() -> new UserNotFoundException());
        Long receiverAccountId = accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), transferCurrency).orElseThrow(() -> new AccountNotFoundException());

        if (senderId.equals(receiver.getId())) {
            throw new SameSenderAndReceiverException();
        }

        Account senderAccount;
        Account receiverAccount;
        boolean senderAccountIdWithHigherId = senderAccountId > receiverAccountId;

        if (senderAccountIdWithHigherId) {
            receiverAccount = accountRepository.findForUpdateById(receiverAccountId).orElseThrow(() -> new AccountNotFoundException());
            senderAccount = accountRepository.findForUpdateById(senderAccountId).orElseThrow(() -> new AccountNotFoundException());
        } else {
            senderAccount = accountRepository.findForUpdateById(senderAccountId).orElseThrow(() -> new AccountNotFoundException());
            receiverAccount = accountRepository.findForUpdateById(receiverAccountId).orElseThrow(() -> new AccountNotFoundException());
        }

        Optional<Transfer> existingTransferOpt = transferRepository.findBySenderAccountIdAndIdempotencyKey(senderAccountId, idempotencyKey);
        String hashedRequest = RequestHasher.hashFields(receiverPhoneNumber, transferAmount.stripTrailingZeros().toPlainString(), transferTitle);

        if (existingTransferOpt.isPresent()) {
            Transfer existingTransfer = existingTransferOpt.get();
            if (hashedRequest.equals(existingTransfer.getRequestHash())) {
                return new TransferResult(existingTransfer, false);
            } else {
                throw new IdempotencyKeyConflictException();
            }
        }

        ZoneId zone = transferProperties.timeZone();
        LocalDate today = LocalDate.ofInstant(clock.instant(), zone);
        Instant startOfToday = today.atStartOfDay(zone).toInstant();
        Instant startOfTomorrow = today.plusDays(1).atStartOfDay(zone).toInstant();

        BigDecimal sentToday = transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccountId, startOfToday, startOfTomorrow);

        if ((sentToday.add(transferAmount)).compareTo(senderAccount.getDailyLimit()) > 0) {
            throw new DailyLimitExceededException(senderAccount.getDailyLimit(), transferCurrency, sentToday, transferAmount);
        }

        senderAccount.debit(transferAmount);
        receiverAccount.credit(transferAmount);

        Transfer transfer = new Transfer(senderAccount, receiverAccount, transferAmount, transferTitle, idempotencyKey, hashedRequest, Instant.now(clock));
        transferRepository.saveAndFlush(transfer);

        return new TransferResult(transfer, true);
    }
}
