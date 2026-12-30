package com.hsp.setup;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.notification.api.DeliveryReason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** B-117: the reasons a mail of {@code change-email} was not sent, in the words of the design (15.6). */
class SetupCommandWordsTest {

    @ParameterizedTest
    @CsvSource({"NO_CONNECTION,the mail server could not be reached (NO_CONNECTION)", "PROVIDER_ERROR,the mail server did not take it (PROVIDER_ERROR)",
        "ADDRESS_REFUSED,the mail server refused the address (ADDRESS_REFUSED)", "NOT_SET_UP,e-mail is not set up on this server (NOT_SET_UP)",
        "DAILY_EMAIL_LIMIT,the e-mails of today are used up (DAILY_EMAIL_LIMIT)", "INTERRUPTED,the send was cut off and is not repeated (INTERRUPTED)",
        "TIMEOUT,the mail server did not answer in time; the message may have arrived and is not sent again (TIMEOUT)"})
    void plainWordsWithTheWordOfTheProgram(DeliveryReason reason, String words) {
        assertThat(SetupCommand.inWords(reason)).isEqualTo(words);
    }

    /** AC-B122.1: every reason that a mail to an address can have. The others belong to a push, the inbox, a switch of the person or a notice. */
    @Test
    void everyReasonOfAMailHasPlainWords() {
        var never = java.util.EnumSet.of(DeliveryReason.OFF_BY_YOU, DeliveryReason.NO_DEVICE, DeliveryReason.ALREADY_READ, DeliveryReason.TOO_MANY, DeliveryReason.NO_LONGER_LINKED,
                DeliveryReason.SOURCE_CLOSED, DeliveryReason.DEVICE_NOT_REGISTERED, DeliveryReason.NO_INBOX);
        for (DeliveryReason reason : java.util.EnumSet.complementOf(never)) {
            assertThat(SetupCommand.inWords(reason)).matches("[a-z][a-z0-9 ,;-]{10,} \\(" + reason + "\\)");
        }
        assertThat(never).allSatisfy(reason -> assertThat(SetupCommand.inWords(reason)).isEqualTo(reason.name()));
    }
}
