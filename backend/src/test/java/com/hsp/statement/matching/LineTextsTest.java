package com.hsp.statement.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.entity.PaymentMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** F-012.1 T-5, design 5.3 and AC-5.6. Long numbers here are made up: they hold 0000 or begin with 555. */
class LineTextsTest {

    @ParameterizedTest
    @CsvSource(delimiter = ';', nullValues = "-", value = {
            "UPI/CR/633700000001/A/ABCD; 633700000001; 633700000001", "X; utr-6337 0000 0001; UTR633700000001", "X; 12345; -", "X; -; -", "X; 0000000000; -", "X; 0; -",
            "NEFT 633700000002 X; 0000000000; 633700000002", "NEFT 633700000002 X; 12345; 633700000002", "NEFT CR ABCDN52026120400001 X; -; ABCDN52026120400001",
            "A12345678 633700000003; -; 633700000003", "ABCDEFGHIJKLMNOP; -; -", "ABCDEFGHIJKL0000123; -; -", "00000000000000; -; -", "63370000000000000000001; -; -",
            "X; 6.337E+11; -", "X; 6.33700000913E+11; -", "X; 6E+11; -", "X 633700000006; 6,337e+11; 633700000006", "X; 6337E0011; 6337E0011", "PAID BY 633700000004@bank; -; -", "PAID BY shop.633700000004@bank 633700000005; -; 633700000005"})
    void theReference(String text, String column, String expected) {
        assertThat(LineTexts.of(text, column).reference()).isEqualTo(expected);
    }

    /** It is the same in every month; as a reference it would make next month's payment "Already recorded". */
    @Test
    void aMobileNumberIsNoReference() {
        String mobile = "91" + "9".repeat(6) + "0000";
        assertThat(LineTexts.of("TRANSFER " + mobile + " MAINT", null).reference()).isNull();
        assertThat(LineTexts.of("TRANSFER " + mobile + " 633700000001", null).reference()).isEqualTo("633700000001");
        assertThat(LineTexts.of("TRANSFER", mobile).reference()).as("the column of the bank is believed").isEqualTo(mobile);
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', nullValues = "-", value = {"UPI/CR/Sunita.Rao_1-x@Bank/A; sunita.rao_1-x@bank", "a@bank; -", "ab@b; -", "ab@bank1; -", "mail name@bank.; name@bank", "no one; -"})
    void theUpiId(String text, String expected) {
        assertThat(LineTexts.of(text, null).upiId()).isEqualTo(expected);
    }

    /** What is left for the signs; a removed piece leaves a bar, so its neighbours never become one word. A short form leaves a broken bar. */
    @ParameterizedTest
    @CsvSource(delimiter = ';', nullValues = "-", value = {
            "A 633700000001 302; 633700000001; A | 302", "A 6337-00000001 302; 633700000001; A | 302", "X633700000001302Y; 633700000001; |", "633700000001633700000001; 633700000001; |",
            "A some@bank 302; -; A | 302", "A ABCD0000302 302; -; A | 302", "A 01-12-2026 302; -; A | 302", "A 1/12/26 302; -; A | 302", "A 1 DEC 2026 302; -; A | 302", "A 01-DEC-26 302; -; A | 302",
            "A 1 FOO 2026; -; A 1 FOO 2026", "C-5 DEC 2026; -; C-5 DEC 2026", "A +915550000302 302; -; A +| 302", "A302X1234567; -; |", "A 1234567 302; -; A | 302", "A 123456 302; -; A 123456 302",
            "2026-27/000123; -; 2026-27/000123", "TRF A/C 101; -; TRF \u00a6 101", "a/c-101 S/O X; -; \u00a6-101 \u00a6 X", "TRF A/C101 S/B302; -; TRF \u00a6101 \u00a6302", "A/CX 1; -; A/CX 1", "WA/C 1; -; WA/C 1"})
    void whatIsLeft(String text, String reference, String expected) {
        assertThat(LineTexts.of(text, reference).words()).isEqualTo(expected);
    }

    @Test
    void phoneNumbersAreGone() {
        String mobile = "9".repeat(6) + "0302";
        for (String form : new String[] {mobile, "0" + mobile, "91" + mobile, "+91" + mobile, "+91 " + mobile, "91-" + mobile}) {
            assertThat(LineTexts.of("A " + form + " B", "633700000001").words()).as(form).isEqualTo("A | B");
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', nullValues = "-", value = {"UPI/CR/633700000001/SUNITA RAO/ABCD/sunita@bank; SUNITA RAO", "IMPS/633700000001/Kiran M./ABCD; Kiran M.", "NEFT/ABCD/X; ABCD", "UPI/CR/FLAT A/X; -",
            "UPI/PAYMENT FROM/RAVI; RAVI", "UPI/RAJ/SHAH; SHAH", "SUNITA RAO BY NEFT; -", "UPI/A-302/R2 D2/DEC; -", "UPI/\u0938\u0941\u0928\u0940\u0924\u093e \u0930\u093e\u0935/X; \u0938\u0941\u0928\u0940\u0924\u093e \u0930\u093e\u0935"})
    void thePayer(String text, String expected) {
        assertThat(LineTexts.of(text, null).payerName()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"chq dep 004512, CHEQUE, BANK_TRANSFER", "CASH CHEQUE, CHEQUE, BANK_TRANSFER", "CDM 1, CASH, BANK_TRANSFER", "CASHBACK UPIX, TRANSFER, BANK_TRANSFER", "upi/x, TRANSFER, UPI", "'', TRANSFER, BANK_TRANSFER"})
    void kindAndMode(String text, String kind, PaymentMode mode) {
        LineTexts t = LineTexts.of(text, null);
        assertThat(t.kind()).hasToString(kind);
        assertThat(t.mode()).isEqualTo(mode);
    }

    /** The last part of a bill number is no cheque number, else a bill could make a line "Already recorded". */
    @Test
    void chequeNumbers() {
        assertThat(LineTexts.of("CLG 004512 0045123 AND 871234", "000077").chequeNumbers()).containsExactlyInAnyOrder("004512", "871234", "000077");
        assertThat(LineTexts.of("BILL 2026-27/000123", null).chequeNumbers()).isEmpty();
    }

    @Test
    void emptyAndHostileTexts() {
        assertThat(LineTexts.of(null, null).words()).isEmpty();
        assertThat(LineTexts.of("$1 \\1 \\E .* (", "633700000001").words()).isEqualTo("$1 \\1 \\E .* (");
        assertThat(LineTexts.of("SECRET NAME/SECRET", "SECRET000001").toString()).doesNotContain("SECRET");
        long start = System.nanoTime();
        for (String s : new String[] {"A".repeat(2000), "1".repeat(2000), "a@".repeat(1000), "1-".repeat(1000), "A 1 ".repeat(500), ".".repeat(2000)}) {
            LineTexts.of(s, "A1".repeat(10));
        }
        assertThat(System.nanoTime() - start).as("no pattern runs away").isLessThan(2_000_000_000L);
    }
}
