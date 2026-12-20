package com.hsp.common.money;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class RupeeWordsTest {

    private static String w(String amount) {
        return RupeeWords.of(new BigDecimal(amount));
    }

    @Test
    void theExamplesOfTheDesign() {
        assertThat(w("105000.50")).isEqualTo("Rupees One Lakh Five Thousand and Fifty Paise Only");
        assertThat(w("2000.00")).isEqualTo("Rupees Two Thousand Only");
        assertThat(w("0.50")).isEqualTo("Fifty Paise Only");
        assertThat(w("101.00")).isEqualTo("Rupees One Hundred One Only");
    }

    @Test
    void edges() {
        assertThat(w("0")).isEqualTo("Rupees Zero Only");
        assertThat(w("1.00")).isEqualTo("Rupees One Only");
        assertThat(w("19.01")).isEqualTo("Rupees Nineteen and One Paise Only");
        assertThat(w("20.00")).isEqualTo("Rupees Twenty Only");
        assertThat(w("99.99")).isEqualTo("Rupees Ninety Nine and Ninety Nine Paise Only");
        assertThat(w("100000")).isEqualTo("Rupees One Lakh Only");
        assertThat(w("9999999.99")).isEqualTo("Rupees Ninety Nine Lakh Ninety Nine Thousand Nine Hundred Ninety Nine and Ninety Nine Paise Only");
        assertThat(w("10000000")).isEqualTo("Rupees One Crore Only");
        assertThat(w("3837.50")).isEqualTo("Rupees Three Thousand Eight Hundred Thirty Seven and Fifty Paise Only");
    }
}
