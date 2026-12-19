package io.github.brolka.paymentapp.account;

import io.github.brolka.paymentapp.account.exception.*;
import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.user.User;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 28)
    private String accountNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal balance;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal dailyLimit;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "currency", nullable = false)
    private Currency currency;

    @Column(nullable = false)
    private Instant createdAt;

    public Account(String accountNumber, Instant createdAt, User user, Currency currency) {
        this.accountNumber = accountNumber;
        this.dailyLimit = currency.getDefaultDailyLimit();
        this.createdAt = createdAt;
        this.status = AccountStatus.ACTIVE;
        this.balance = BigDecimal.ZERO;
        this.currency = currency;
        this.user = user;
    }

    protected Account() {
    }

    public Long getId() {
        return id;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public void close() {
        if (this.status == AccountStatus.CLOSED) {
            throw new AccountClosedException(accountNumber);
        }
        if (this.balance.compareTo(BigDecimal.ZERO) != 0) {
            throw new AccountBalanceNotZeroException(accountNumber);
        }
        this.status = AccountStatus.CLOSED;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void credit(BigDecimal amount) {
        validateAmount(amount);

        if (AccountStatus.ACTIVE != this.status) {
            throw new AccountClosedException(accountNumber);
        }
        this.balance = this.balance.add(amount);
    }

    public void debit(BigDecimal amount) {
        validateAmount(amount);

        if (AccountStatus.ACTIVE != this.status) {
            throw new AccountClosedException(accountNumber);
        }
        if (this.balance.compareTo(amount) < 0) {
            throw new InsufficientFundsException(accountNumber);
        }
        this.balance = this.balance.subtract(amount);
    }

    public BigDecimal getDailyLimit() {
        return dailyLimit;
    }

    public void changeDailyLimit(BigDecimal dailyLimit) {
        if (AccountStatus.ACTIVE != this.status) {
            throw new AccountClosedException(accountNumber);
        }
        if (dailyLimit.compareTo(BigDecimal.ZERO) <= 0) {
            throw new DailyLimitNotPositiveException(dailyLimit);
        }
        if (dailyLimit.compareTo(this.currency.getMaxDailyLimit()) > 0) {
            throw new DailyLimitAboveMaximumException(this.currency.getCode(), this.currency.getMaxDailyLimit().stripTrailingZeros(), dailyLimit.stripTrailingZeros());
        }
        this.dailyLimit = dailyLimit;
    }

    public User getUser() {
        return user;
    }

    public Currency getCurrency() {
        return currency;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    private void validateAmount(BigDecimal amount) {
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new AmountNotPositiveException(amount);
        }
        if (this.currency.getFractionDigits() < amount.stripTrailingZeros().scale()) {
            throw new TooManyDecimalPlacesException(this.currency.getFractionDigits(), this.currency.getCode(), amount);
        }
    }

    public void checkRemainingDailyLimit(BigDecimal sentToday, BigDecimal transferAmount) {
        if (sentToday.add(transferAmount).compareTo(getDailyLimit()) > 0) {
            throw new DailyLimitExceededException(getDailyLimit(), getCurrency().getCode(), sentToday, transferAmount);
        }
    }

    @Override
    public String toString() {
        return "Account{" +
                "id=" + id +
                ", accountNumber='" + mask(accountNumber) + '\'' +
                ", status=" + status +
                ", userId=" + user.getId() +
                ", currency=" + currency.getCode() +
                ", createdAt=" + createdAt +
                '}';
    }

    private static String mask(String accountNumber) {
        if (accountNumber == null || accountNumber.length() < 4) {
            return "****";
        }

        return "****" + accountNumber.substring(accountNumber.length() - 4);
    }
}
