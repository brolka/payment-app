package io.github.brolka.paymentapp.account;

import io.github.brolka.paymentapp.account.exception.AccountAlreadyExistsException;
import io.github.brolka.paymentapp.account.exception.AccountClosedException;
import io.github.brolka.paymentapp.account.exception.AccountNotFoundException;
import io.github.brolka.paymentapp.account.exception.DailyLimitAboveMaximumException;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.currency.CurrencyRepository;
import io.github.brolka.paymentapp.currency.exception.UnsupportedCurrencyException;
import io.github.brolka.paymentapp.user.User;
import io.github.brolka.paymentapp.user.UserRepository;
import io.github.brolka.paymentapp.user.exception.UserNotFoundException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class AccountService {

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final CurrencyRepository currencyRepository;
    private final Clock clock;
    private final IbanGenerator ibanGenerator;

    public AccountService(UserRepository userRepository, AccountRepository accountRepository, CurrencyRepository currencyRepository, Clock clock, IbanGenerator ibanGenerator) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.currencyRepository = currencyRepository;
        this.clock = clock;
        this.ibanGenerator = ibanGenerator;
    }

    @Transactional
    public Account openAccount(Long userId, String currencyCode) {
        User user = userRepository.findById(userId).orElseThrow(() -> new UserNotFoundException());
        Currency currency = currencyRepository.findById(currencyCode).orElseThrow(() -> new UnsupportedCurrencyException(currencyCode));
        boolean accountAlreadyExists = accountRepository.existsByUserIdAndCurrencyCode(user.getId(), currency.getCode());

        if (accountAlreadyExists) {
            throw new AccountAlreadyExistsException(currency.getCode());
        }

        String accountNumber = ibanGenerator.generate(accountRepository.nextAccountNumberSequence());

        Account account = new Account(accountNumber, Instant.now(clock), user, currency);

        try {
            return accountRepository.saveAndFlush(account);

        } catch (DataIntegrityViolationException exc) {
            if (exc.getCause() instanceof ConstraintViolationException cve) {
                String constraintName = cve.getConstraintName();

                if ("unique_accounts_user_id_currency".equals(constraintName)) {
                    throw new AccountAlreadyExistsException(currency.getCode());
                }
            }
            throw exc;
        }
    }

    @Transactional(readOnly = true)
    public List<Account> getUserAccounts(Long userId) {
        return accountRepository.findAllByUserIdOrderByCreatedAtAscIdAsc(userId);
    }

    @Transactional
    public Account closeAccount(Long userId, String accountNumber) {
        Account account = accountRepository.findForUpdateByAccountNumberAndUserId(accountNumber, userId).orElseThrow(() -> new AccountNotFoundException());

        account.close();

        return account;
    }

    @Transactional
    public Account changeDailyLimit(Long userId, String accountNumber, BigDecimal newDailyLimit) {
        Account account = accountRepository.findForUpdateByAccountNumberAndUserId(accountNumber, userId).orElseThrow(() -> new AccountNotFoundException());

        account.changeDailyLimit(newDailyLimit);

        return account;
    }
}
