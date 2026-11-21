package io.github.brolka.paymentapp.account;


import io.github.brolka.paymentapp.currency.Currency;
import io.github.brolka.paymentapp.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccountTest {

    private Account account;

    @BeforeEach
    void setUp() {
        Currency pln = mock(Currency.class);
        when(pln.getCode()).thenReturn("PLN");
        when(pln.getFractionDigits()).thenReturn((short) 2);
        when(pln.getMaxDailyLimit()).thenReturn(new BigDecimal("200000.0000"));
        when(pln.getDefaultDailyLimit()).thenReturn(new BigDecimal("20000.0000"));

        User user = new User("John", "Smith", "john_smith@example.com", "+48001001001", "hash", Instant.now());
        account = new Account("001", Instant.now(), user, pln);
    }

    @Test
    void creditIncreasesBalance() {
        account.credit(new BigDecimal("1000"));

        assertThat(account.getBalance()).isEqualByComparingTo("1000");
    }

    @Test
    void creditOnClosedAccountThrowsException() {
        account.close();

        assertThatThrownBy(() -> account.credit(new BigDecimal("1000")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Account is closed.");
    }

    @Test
    void creditWithNegativeAmountThrowsException() {
        assertThatThrownBy(() -> account.credit(new BigDecimal("-1000")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Amount must be positive.");
    }

    @Test
    void creditWithTooManyDecimalPlacesThrowsException() {
        assertThatThrownBy(() -> account.credit(new BigDecimal("1000.123")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Amount can have at most 2 decimal places for PLN");
    }

    @Test
    void creditWithZeroAmountThrowsException() {
        assertThatThrownBy(() -> account.credit(BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Amount must be positive.");
    }

    @Test
    void creditWithTrailingZerosIsAccepted() {
        account.credit(new BigDecimal("1000.120"));

        assertThat(account.getBalance()).isEqualByComparingTo("1000.120");
    }

    @Test
    void debitDecreasesBalance() {
        account.credit(new BigDecimal("1000"));
        account.debit(new BigDecimal("200"));

        assertThat(account.getBalance()).isEqualByComparingTo("800");
    }

    @Test
    void debitOnClosedAccountThrowsException() {
        account.close();

        assertThatThrownBy(() -> account.debit(new BigDecimal("1000")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Account is closed.");
    }

    @Test
    void debitWithInsufficientFundsThrowsException() {
        account.credit(new BigDecimal("1000"));

        assertThatThrownBy(() -> account.debit(new BigDecimal("1200")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Insufficient funds.");
    }

    @Test
    void debitWithNegativeAmountThrowsException() {
        assertThatThrownBy(() -> account.debit(new BigDecimal("-1000")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Amount must be positive.");
    }

    @Test
    void debitWithTooManyDecimalPlacesThrowsException() {
        assertThatThrownBy(() -> account.debit(new BigDecimal("1000.123")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Amount can have at most 2 decimal places for PLN");
    }

    @Test
    void debitWithZeroAmountThrowsException() {
        assertThatThrownBy(() -> account.debit(BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Amount must be positive.");
    }

    @Test
    void debitWithTrailingZerosIsAccepted() {
        account.credit(new BigDecimal("1000"));
        account.debit(new BigDecimal("200.120"));

        assertThat(account.getBalance()).isEqualByComparingTo("799.880");
    }

    @Test
    void debitOfWholeBalanceIsAccepted() {
        account.credit(new BigDecimal("1000.00"));
        account.debit(new BigDecimal("1000"));

        assertThat(account.getBalance()).isZero();
    }

    @Test
    void closeSetsStatusToClosed() {
        account.close();

        assertThat(account.getStatus()).isEqualTo(AccountStatus.CLOSED);
    }

    @Test
    void closeOnAlreadyClosedAccountThrowsException() {
        account.close();

        assertThatThrownBy(() -> account.close())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Account is already closed.");
    }

    @Test
    void closeWithNonZeroBalanceThrowsException() {
        account.credit(new BigDecimal("1000.00"));

        assertThatThrownBy(() -> account.close())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Account balance must be 0 to close the account.");
    }

    @Test
    void closeAfterWithdrawingWholeBalanceIsAccepted() {
        account.credit(new BigDecimal("1000.00"));
        account.debit(new BigDecimal("1000.00"));
        account.close();

        assertThat(account.getStatus()).isEqualTo(AccountStatus.CLOSED);
    }

    @Test
    void changeDailyLimitUpdatesLimit() {
        account.changeDailyLimit(new BigDecimal("1000.00"));

        assertThat(account.getDailyLimit()).isEqualByComparingTo("1000.00");
    }

    @Test
    void changeDailyLimitOnClosedAccountThrowsException() {
        account.close();

        assertThatThrownBy(() -> account.changeDailyLimit(new BigDecimal("1000.00")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Account is closed.");
    }

    @Test
    void changeDailyLimitWithNegativeLimitThrowsException() {
        assertThatThrownBy(() -> account.changeDailyLimit(new BigDecimal("-1000")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The new limit must be positive.");
    }

    @Test
    void changeDailyLimitAboveMaxThrowsException() {
        assertThatThrownBy(() -> account.changeDailyLimit(new BigDecimal("200000.01")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The maximum daily limit for PLN is 200000");
    }

    @Test
    void changeDailyLimitToMaxIsAccepted() {
        account.changeDailyLimit(new BigDecimal("200000"));

        assertThat(account.getDailyLimit()).isEqualByComparingTo("200000");
    }

    @Test
    void changeDailyLimitWithZeroLimitThrowsException() {
        assertThatThrownBy(() -> account.changeDailyLimit(BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The new limit must be positive.");
    }

}
