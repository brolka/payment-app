package io.github.brolka.paymentapp.account;

import java.math.BigInteger;

public class IbanGenerator {

    private static final String COUNTRY_CODE = "PL";
    private static final String COUNTRY_CODE_NUMERIC = "2521";
    private static final String CHECK_DIGITS_PLACEHOLDER = "00";
    private static final BigInteger IBAN_MODULUS = BigInteger.valueOf(97);
    private static final long MAX_SEQUENCE_NUMBER = 9_999_999_999_999_999L;
    private final String bankCode;

    public IbanGenerator(String bankCode) {
        this.bankCode = bankCode;
    }

    public String generate(long sequenceNumber) {
        if (sequenceNumber <= 0 || sequenceNumber > MAX_SEQUENCE_NUMBER) {
            throw new IllegalArgumentException("Sequence number must be between 1 and " + MAX_SEQUENCE_NUMBER + ", but was " + sequenceNumber);
        }

        String accountNumber = String.format("%016d", sequenceNumber);
        String bban = bankCode + accountNumber;
        String checkSumInput = bban + COUNTRY_CODE_NUMERIC + CHECK_DIGITS_PLACEHOLDER;
        BigInteger checkSumNumber = new BigInteger(checkSumInput);
        int remainder = checkSumNumber.mod(IBAN_MODULUS).intValue();
        int checkDigitsValue = (IBAN_MODULUS.intValue() - remainder) + 1;
        String checkDigits = String.format("%02d", checkDigitsValue);

        return COUNTRY_CODE + checkDigits + bban;
    }
}
