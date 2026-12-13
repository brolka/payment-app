package io.github.brolka.paymentapp.deposit;

import io.github.brolka.paymentapp.account.Account;
import io.github.brolka.paymentapp.account.AccountRepository;
import io.github.brolka.paymentapp.account.exception.AccountNotFoundException;
import io.github.brolka.paymentapp.common.RequestHasher;
import io.github.brolka.paymentapp.common.exception.IdempotencyKeyConflictException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@Service
public class DepositService {

    private final DepositRepository depositRepository;
    private final AccountRepository accountRepository;
    private final Clock clock;

    public DepositService(DepositRepository depositRepository, AccountRepository accountRepository, Clock clock) {
        this.depositRepository = depositRepository;
        this.accountRepository = accountRepository;
        this.clock = clock;
    }

    @Transactional
    public DepositResult deposit(String idempotencyKey, Long userId, String accountNumber, BigDecimal amount) {
        Account account = accountRepository.findForUpdateByAccountNumberAndUserId(accountNumber, userId).orElseThrow(() -> new AccountNotFoundException());

        Optional<Deposit> existingDepositOpt = depositRepository.findByAccountIdAndIdempotencyKey(account.getId(), idempotencyKey);
        String requestHash = computeRequestHash(accountNumber, amount);

        if (existingDepositOpt.isPresent()) {
            Deposit existingDeposit = existingDepositOpt.get();
            if (requestHash.equals(existingDeposit.getRequestHash())) {
                return new DepositResult(existingDeposit, false);
            } else {
                throw new IdempotencyKeyConflictException();
            }
        } else {
            account.credit(amount);
            Deposit deposit = new Deposit(account, amount, idempotencyKey, requestHash, Instant.now(clock));
            depositRepository.saveAndFlush(deposit);
            return new DepositResult(deposit, true);
        }
    }

    private String computeRequestHash(String accountNumber, BigDecimal amount) {
        return RequestHasher.sha256(accountNumber + "|" + amount.stripTrailingZeros().toPlainString());
    }
}
