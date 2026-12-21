package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.notification.api.ChannelSender.Outcome;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Map;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.eclipse.angus.mail.util.MailConnectException;
import org.eclipse.angus.mail.util.SocketConnectException;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;

/**
 * AC-8.2, AC-8.3 for e-mail, and the finding of the slice A test report: an answer is TEMPORARY only when the message certainly did not
 * reach the server. Anything that may have been delivered is permanent, so nothing is sent twice (R-1).
 */
class EmailErrorsTest {

    private static SendResult mapped(Throwable t) {
        return EmailErrors.map(new MailSendException("failed", t));
    }

    @Test
    void noConnectionIsTemporary() {
        SocketConnectException connect = new SocketConnectException("no route", new ConnectException("refused"), "mail.example", 25, 10000);
        assertThat(mapped(new MailConnectException(connect))).isEqualTo(SendResult.temporary(DeliveryReason.NO_CONNECTION));
        assertThat(mapped(new MessagingException("x", new UnknownHostException("mail.example")))).isEqualTo(SendResult.temporary(DeliveryReason.NO_CONNECTION));
    }

    @Test
    void aFourHundredAnswerMeansNotTakenSoTryAgain() {
        for (int code : new int[] {421, 450, 451, 452}) {
            SMTPSendFailedException e = new SMTPSendFailedException("RCPT", code, "try later", null, null, null, null);
            assertThat(mapped(e)).as("code %d", code).isEqualTo(SendResult.temporary(DeliveryReason.PROVIDER_BUSY));
        }
    }

    @Test
    void aFiveHundredAnswerIsPermanent() throws Exception {
        SMTPAddressFailedException refused = new SMTPAddressFailedException(new InternetAddress("a@b.example"), "RCPT TO", 550, "no such user");
        assertThat(mapped(refused)).isEqualTo(SendResult.permanent(DeliveryReason.ADDRESS_REFUSED));
        SMTPSendFailedException other = new SMTPSendFailedException("DATA", 554, "rejected", null, null, null, null);
        assertThat(mapped(other)).isEqualTo(SendResult.permanent(DeliveryReason.PROVIDER_ERROR));
        SMTPSendFailedException mailbox = new SMTPSendFailedException("RCPT", 553, "bad name", null, null, null, null);
        assertThat(mapped(mailbox)).isEqualTo(SendResult.permanent(DeliveryReason.ADDRESS_REFUSED));
    }

    @Test
    void aLoginProblemIsPermanentAndNeverRetried() {
        assertThat(EmailErrors.map(new MailAuthenticationException(new AuthenticationFailedException("535")))).isEqualTo(SendResult.permanent(DeliveryReason.PROVIDER_ERROR));
    }

    /** R-1: the data may have been written and accepted; a read time-out or a broken connection must never give a second e-mail. */
    @Test
    void aTimeoutOrBrokenConnectionAfterConnectingIsNeverTemporary() {
        assertThat(mapped(new MessagingException("read", new SocketTimeoutException("Read timed out")))).isEqualTo(SendResult.permanent(DeliveryReason.TIMEOUT));
        assertThat(mapped(new MessagingException("broken", new IOException("Connection reset")))).isEqualTo(SendResult.permanent(DeliveryReason.PROVIDER_ERROR));
        assertThat(EmailErrors.map(new IllegalStateException("anything else"))).isEqualTo(SendResult.permanent(DeliveryReason.PROVIDER_ERROR));
    }

    @Test
    void noThrowableEverMapsToAnAcceptance() {
        for (Throwable t : new Throwable[] {new RuntimeException(), new Error("x"), new MessagingException(), new IOException()}) {
            assertThat(EmailErrors.map(t).outcome()).isNotEqualTo(Outcome.ACCEPTED);
        }
    }

    @Test
    void springCollectsTheFailureOfEachMessageAndTheOuterOneIsNotLookedAtAlone() {
        MailSendException m = new MailSendException(Map.of("msg", new SMTPSendFailedException("DATA", 451, "later", null, null, null, null)));
        assertThat(EmailErrors.map(m)).isEqualTo(SendResult.temporary(DeliveryReason.PROVIDER_BUSY));
    }
}
