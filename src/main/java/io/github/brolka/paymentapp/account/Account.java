package io.github.brolka.paymentapp.account;

import io.github.brolka.paymentapp.user.User;
import io.github.brolka.paymentapp.currency.Currency;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name="accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 24)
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
            throw new IllegalStateException("Account is already closed.");
        }
        if (this.balance.compareTo(BigDecimal.ZERO) != 0) {
            throw new IllegalStateException("Account balance must be 0 to close the account.");
        }
        this.status = AccountStatus.CLOSED;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void credit(BigDecimal amount) {
        validateAmount(amount);

        if (AccountStatus.ACTIVE != this.status) {
            throw new IllegalStateException("Account is closed.");
        }
        this.balance = this.balance.add(amount);
    }

    public void debit(BigDecimal amount) {
        validateAmount(amount);

        if (AccountStatus.ACTIVE != this.status) {
            throw new IllegalStateException("Account is closed.");
        }
        if (this.balance.compareTo(amount) < 0) {
            throw new IllegalStateException("Insufficient funds.");
        }
        this.balance = this.balance.subtract(amount);
    }

    public BigDecimal getDailyLimit() {
        return dailyLimit;
    }

    public void changeDailyLimit(BigDecimal dailyLimit) {
        if (AccountStatus.ACTIVE != this.status) {
            throw new IllegalStateException("Account is closed.");
        }
        if (dailyLimit.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("The new limit must be positive.");
        }
        if (dailyLimit.compareTo(this.currency.getMaxDailyLimit()) > 0) {
            throw new IllegalArgumentException("The maximum daily limit for "  + this.currency.getCode() + " is " + this.currency.getMaxDailyLimit().stripTrailingZeros().toPlainString());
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
            throw new IllegalArgumentException("Amount must be positive.");
        }
        if (this.currency.getFractionDigits() < amount.stripTrailingZeros().scale()) {
            throw new IllegalArgumentException("Amount can have at most " + this.currency.getFractionDigits() +  " decimal places for " + this.currency.getCode());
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
