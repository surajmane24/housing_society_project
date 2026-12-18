package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.entity.ChargeMethod;
import com.hsp.billing.service.ChargeCalculator;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** The money rules of design 5.3 (BR-10): BigDecimal, half up. */
class ChargeCalculatorTest {

    static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void fixedIsTheRate() {
        assertThat(ChargeCalculator.amount(ChargeMethod.FIXED_PER_FLAT, d("500.5"), d("1.00"))).isEqualByComparingTo("500.50").hasScaleOf(2);
    }

    @Test
    void perSqftIsRateTimesArea() {
        assertThat(ChargeCalculator.amount(ChargeMethod.PER_SQFT, d("2.75"), d("850.00"))).isEqualByComparingTo("2337.50");
    }

    @Test
    void halfUpOnTheThirdDecimal() {
        assertThat(ChargeCalculator.amount(ChargeMethod.PER_SQFT, d("0.01"), d("0.50"))).isEqualByComparingTo("0.01");
        assertThat(ChargeCalculator.amount(ChargeMethod.PER_SQFT, d("0.01"), d("0.49"))).isEqualByComparingTo("0.00");
        assertThat(ChargeCalculator.amount(ChargeMethod.PER_SQFT, d("1.15"), d("1.30"))).isEqualByComparingTo("1.50");
        assertThat(ChargeCalculator.amount(ChargeMethod.PER_SQFT, d("2.35"), d("0.10"))).isEqualByComparingTo("0.24");
    }

    @Test
    void perUnitIsRateTimesUnits() {
        assertThat(ChargeCalculator.amount(ChargeMethod.PER_UNIT, d("500.00"), d("3.00"))).isEqualByComparingTo("1500.00");
    }

    @Test
    void biggestAllowedAmountsDoNotOverflow() {
        assertThat(ChargeCalculator.amount(ChargeMethod.PER_SQFT, d("1000.00"), d("99999.99"))).isEqualByComparingTo("99999990.00");
    }
}
