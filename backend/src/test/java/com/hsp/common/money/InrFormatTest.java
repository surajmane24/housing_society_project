package com.hsp.common.money;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class InrFormatTest {

    @Test
    void groupsLikeIndia() {
        assertThat(InrFormat.format(new BigDecimal("0"))).isEqualTo("₹0.00");
        assertThat(InrFormat.format(new BigDecimal("0.5"))).isEqualTo("₹0.50");
        assertThat(InrFormat.format(new BigDecimal("999.99"))).isEqualTo("₹999.99");
        assertThat(InrFormat.format(new BigDecimal("1000"))).isEqualTo("₹1,000.00");
        assertThat(InrFormat.format(new BigDecimal("99999.99"))).isEqualTo("₹99,999.99");
        assertThat(InrFormat.format(new BigDecimal("105000.5"))).isEqualTo("₹1,05,000.50");
        assertThat(InrFormat.format(new BigDecimal("9999999.99"))).isEqualTo("₹99,99,999.99");
        assertThat(InrFormat.format(new BigDecimal("123456789.10"))).isEqualTo("₹12,34,56,789.10");
    }

    @Test
    void roundsHalfUpToTwoDecimalsAndKeepsTheSign() {
        assertThat(InrFormat.format(new BigDecimal("2.005"))).isEqualTo("₹2.01");
        assertThat(InrFormat.format(new BigDecimal("-1500"))).isEqualTo("-₹1,500.00");
    }
}
