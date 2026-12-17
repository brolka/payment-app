package io.github.brolka.paymentapp.transfer;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.account.AccountRepository;
import io.github.brolka.paymentapp.account.exception.AccountNotFoundException;
import io.github.brolka.paymentapp.common.RequestHasher;
import io.github.brolka.paymentapp.common.exception.IdempotencyKeyConflictException;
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

        User receiver = userRepository.findByPhoneNumber(receiverPhoneNumber).orElseThrow(() -> new UserNotFoundException());
        if (senderId.equals(receiver.getId())) {
            throw new SameSenderAndReceiverException();
        }

        Long senderAccountId = accountRepository.findIdByUserIdAndCurrencyCode(senderId, transferCurrency).orElseThrow(() -> new AccountNotFoundException());
        Long receiverAccountId = accountRepository.findIdByUserIdAndCurrencyCode(receiver.getId(), transferCurrency).orElseThrow(() -> new AccountNotFoundException());

        LockedAccounts lockedAccounts = lockAccountsInIdOrder(senderAccountId, receiverAccountId);
        Account senderAccount = lockedAccounts.senderAccount();
        Account receiverAccount = lockedAccounts.receiverAccount();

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

        BigDecimal sentToday = amountSentToday(senderAccountId);
        senderAccount.checkRemainingDailyLimit(sentToday, transferAmount);

        senderAccount.debit(transferAmount);
        receiverAccount.credit(transferAmount);

        Transfer transfer = new Transfer(senderAccount, receiverAccount, transferAmount, transferTitle, idempotencyKey, hashedRequest, Instant.now(clock));
        transferRepository.saveAndFlush(transfer);

        return new TransferResult(transfer, true);
    }

    private LockedAccounts lockAccountsInIdOrder(Long senderAccountId, Long receiverAccountId) {
        if (senderAccountId < receiverAccountId) {
            Account senderAccount = lockAccount(senderAccountId);
            Account receiverAccount = lockAccount(receiverAccountId);
            return new LockedAccounts(senderAccount, receiverAccount);
        }
        Account receiverAccount = lockAccount(receiverAccountId);
        Account senderAccount = lockAccount(senderAccountId);
        return new LockedAccounts(senderAccount, receiverAccount);
    }

    private Account lockAccount(Long accountId) {
        return accountRepository.findForUpdateById(accountId).orElseThrow(() -> new IllegalStateException("Account " + accountId + " not found while locking, but its id was just resolved."));
    }

    private record LockedAccounts(Account senderAccount, Account receiverAccount) {
    }

    private BigDecimal amountSentToday(Long senderAccountId) {
        ZoneId zone = transferProperties.timeZone();
        LocalDate today = LocalDate.ofInstant(clock.instant(), zone);
        Instant startOfToday = today.atStartOfDay(zone).toInstant();
        Instant startOfTomorrow = today.plusDays(1).atStartOfDay(zone).toInstant();

        return transferRepository.sumAmountBySenderAccountIdAndCreatedAtBetween(senderAccountId, startOfToday, startOfTomorrow);
    }

}
