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
        "DAILY_EMAIL_LIMIT,the e-mails of today are used up (DAILY_EMAIL_LIMIT)", "INTERRUPTED,the send was cut off and is not repeated (INTERRUPTED)"})
    void plainWordsWithTheWordOfTheProgram(DeliveryReason reason, String words) {
        assertThat(SetupCommand.inWords(reason)).isEqualTo(words);
    }

    @Test
    void anyOtherReasonByItsWordAlone() {
        assertThat(SetupCommand.inWords(DeliveryReason.PROVIDER_BUSY)).isEqualTo("PROVIDER_BUSY");
        assertThat(SetupCommand.inWords(DeliveryReason.SOCIETY_EMAIL_LIMIT)).isEqualTo("SOCIETY_EMAIL_LIMIT");
    }
}
