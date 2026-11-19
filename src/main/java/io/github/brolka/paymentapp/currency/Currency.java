package io.github.brolka.paymentapp.currency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;

@Entity
@Table(name = "currencies")
public class Currency {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 3)
    private String code;

    @Column(nullable = false)
    private Short fractionDigits;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal defaultDailyLimit;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal maxDailyLimit;

    protected Currency() {

    }

    public String getCode() {
        return code;
    }

    public Short getFractionDigits() {
        return fractionDigits;
    }

    public BigDecimal getDefaultDailyLimit() {
        return defaultDailyLimit;
    }

    public BigDecimal getMaxDailyLimit() {
        return maxDailyLimit;
    }

    @Override
    public String toString() {
        return "Currency{" +
                "code='" + code + '\'' +
                ", fractionDigits=" + fractionDigits +
                ", defaultDailyLimit=" + defaultDailyLimit +
                ", maxDailyLimit=" + maxDailyLimit +
                '}';
    }
}
