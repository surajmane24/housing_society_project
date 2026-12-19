package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.dto.RateInput;
import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.billing.service.ChargeRules;
import com.hsp.common.error.FieldViolation;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Every rate rule of design 3.3. */
class ChargeRulesTest {

    static BigDecimal d(String v) {
        return v == null ? null : new BigDecimal(v);
    }

    static RateInput rate(String res, String com, String unit) {
        return new RateInput(d(res), d(com), d(unit));
    }

    static List<String> keys(List<FieldViolation> v) {
        return v.stream().map(x -> x.field() + ":" + x.messageKey()).toList();
    }

    @Test
    void fixedPerFlatNeedsOneRateAndNoUnitRate() {
        assertThat(ChargeRules.checkRate(ChargeMethod.FIXED_PER_FLAT, rate("500.00", null, null), "")).isEmpty();
        assertThat(ChargeRules.checkRate(ChargeMethod.FIXED_PER_FLAT, rate(null, "750.00", null), "")).isEmpty();
        assertThat(keys(ChargeRules.checkRate(ChargeMethod.FIXED_PER_FLAT, rate(null, null, null), ""))).containsExactly("residentialRate:validation.rateRequired");
        assertThat(keys(ChargeRules.checkRate(ChargeMethod.FIXED_PER_FLAT, rate("500.00", null, "5.00"), "rate."))).containsExactly("rate.unitRate:validation.rateNotForMethod");
    }

    @Test
    void limitsPerMethod() {
        assertThat(ChargeRules.checkRate(ChargeMethod.FIXED_PER_FLAT, rate("1000000.00", "0.01", null), "")).isEmpty();
        assertThat(keys(ChargeRules.checkRate(ChargeMethod.FIXED_PER_FLAT, rate("1000000.01", null, null), ""))).containsExactly("residentialRate:validation.rateRange");
        assertThat(ChargeRules.checkRate(ChargeMethod.PER_SQFT, rate("1000.00", null, null), "")).isEmpty();
        assertThat(keys(ChargeRules.checkRate(ChargeMethod.PER_SQFT, rate("1000.01", null, null), ""))).containsExactly("residentialRate:validation.rateRange");
        assertThat(keys(ChargeRules.checkRate(ChargeMethod.PER_SQFT, rate(null, "0.00", null), ""))).containsExactly("commercialRate:validation.rateRange");
        assertThat(ChargeRules.checkRate(ChargeMethod.PER_UNIT, rate(null, null, "100000.00"), "")).isEmpty();
        assertThat(keys(ChargeRules.checkRate(ChargeMethod.PER_UNIT, rate(null, null, "100000.01"), ""))).containsExactly("unitRate:validation.rateRange");
        assertThat(ChargeRules.checkRate(ChargeMethod.PER_SQFT, rate("1000.01", null, null), "").get(0).params()).containsEntry("min", "0.01").containsEntry("max", "1000.00");
    }

    @Test
    void perUnitNeedsAUnitRateAndNoAreaRates() {
        assertThat(keys(ChargeRules.checkRate(ChargeMethod.PER_UNIT, rate(null, null, null), ""))).containsExactly("unitRate:validation.rateRequired");
        assertThat(keys(ChargeRules.checkRate(ChargeMethod.PER_UNIT, rate("5.00", "6.00", "500.00"), ""))).containsExactly(
                "residentialRate:validation.rateNotForMethod", "commercialRate:validation.rateNotForMethod");
    }

    @Test
    void perUnitAppliesToSelectedFlatsOnly() {
        assertThat(ChargeRules.checkAppliesTo(ChargeMethod.PER_UNIT, AppliesTo.SELECTED_FLATS)).isEmpty();
        assertThat(keys(ChargeRules.checkAppliesTo(ChargeMethod.PER_UNIT, AppliesTo.ALL_FLATS))).containsExactly("appliesTo:validation.perUnitNeedsSelected");
        assertThat(ChargeRules.checkAppliesTo(ChargeMethod.PER_SQFT, AppliesTo.RENTED_FLATS)).isEmpty();
    }
}
