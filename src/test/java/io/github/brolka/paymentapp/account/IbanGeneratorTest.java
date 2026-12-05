package io.github.brolka.paymentapp.account;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class IbanGeneratorTest {

    private IbanGenerator ibanGenerator;

    @BeforeEach
    void setUp() {
        ibanGenerator = new IbanGenerator("10901014");
    }

    @Test
    void generateWithSequenceNumberOneReturnsIbanWithLeadingZeroCheckDigits() {
        String iban = ibanGenerator.generate(1);

        assertThat(iban).isEqualTo("PL07109010140000000000000001");
    }

    @Test
    void generateWithOfficialExampleReturnsValidIban() {
        String iban = ibanGenerator.generate(71219812874L);

        assertThat(iban).isEqualTo("PL61109010140000071219812874");
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, 10_000_000_000_000_000L})
    void generateWithInvalidSequenceNumberThrowsIllegalArgumentException(long sequenceNumber) {
        assertThatThrownBy(() -> ibanGenerator.generate(sequenceNumber))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be between 1 and 9999999999999999");
    }
}
