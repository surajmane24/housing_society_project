package com.hsp.common.money;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.money.MoneyText.Side;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** F-012.1 AC-3.2. */
class MoneyTextTest {

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {"1,23,456.00; 123456.00", "123,456.00; 123456.00", "1,234,567.89; 1234567.89", "12,34,567.89; 1234567.89", "\u20b95,000; 5000.00", "\u20b9 5,000.5; 5000.50",
            "5000.5; 5000.50", "5000; 5000.00", "0.01; 0.01", "0; 0.00", "0.00; 0.00", "Rs 500; 500.00", "Rs.500; 500.00", "rs. 1,500.00; 1500.00", "INR 99,99,999.99; 9999999.99", "-12.00; -12.00",
            "- 12.00; -12.00", "\u20b9-12.00; -12.00", "+12; 12.00", "'\u00a0 7,500.00 '; 7500.00", "9999999999999; 9999999999999.00"})
    void readsAnAmountToThePaisa(String text, BigDecimal amount) {
        assertThat(MoneyText.parse(text)).get().satisfies(a -> {
            assertThat(a.amount()).isEqualTo(amount);
            assertThat(a.side()).isNull();
        });
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {"1,500.00 Cr; CREDIT", "1,500.00Cr; CREDIT", "1,500.00 CR.; CREDIT", "1,500.00 dr; DEBIT", "INR 1,500 Dr; DEBIT"})
    void readsTheSideBehindIt(String text, Side side) {
        assertThat(MoneyText.parse(text)).get().satisfies(a -> {
            assertThat(a.amount()).isEqualByComparingTo("1500");
            assertThat(a.side()).isEqualTo(side);
        });
    }

    /** Nothing is rounded, guessed or worked out. */
    @ParameterizedTest
    @ValueSource(strings = {"", " ", "1e2", "1E2", "1.234", "1.000,00", "5000.", ".5", "(500.00)", "1,2,3", "12,34", "1,23,45", "1234,567", "1,,000", "--5", "-\u20b9-5", "=1+1", "=5000", "5000 x", "5 000",
            "$5", "\u0967\u0968\u0969", "1,500.00 CrDr", "Cr 500", "NaN", "0x10", "12345678901234", "5000\u200b", "1500.00\n1500.00", "11111111111111111111111111111111111111111111111111"})
    void everythingElseIsNotRead(String text) {
        assertThat(MoneyText.parse(text)).isEmpty();
    }

    @Test
    void nullIsNotReadAndTheValueIsNotInTheToString() {
        assertThat(MoneyText.parse(null)).isEmpty();
        assertThat(MoneyText.parse("4711.00 Cr").orElseThrow().toString()).isEqualTo("Amount[CREDIT]");
    }
}
