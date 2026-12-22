package com.hsp.notification.email;

import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;

/**
 * Maps what the mail server or the network did to a {@link SendResult} (design 5.4, AC-8.2, AC-8.3). The rule that matters (R-1, test
 * report slice A): <b>TEMPORARY only when the message certainly did not reach the server</b> (no connection, or the server said
 * "try later" with a 4xx answer). Anything after the message data was written without a clear answer (a read time-out, a broken
 * connection) may have been delivered, so it is a permanent failure and is never sent again: no double e-mails.
 */
final class EmailErrors {

    private EmailErrors() {}

    static SendResult map(Throwable error) {
        List<Throwable> chain = chainOf(error);
        // 1. the server answered with a code: 4xx = not taken, try later; 5xx = refused
        for (Throwable t : chain) {
            if (t instanceof SMTPAddressFailedException a) {
                return byCode(a.getReturnCode(), true);
            }
            if (t instanceof SMTPSendFailedException s) {
                return byCode(s.getReturnCode(), false);
            }
        }
        // 2. login refused: nothing was sent, but trying again does not help
        for (Throwable t : chain) {
            if (t instanceof AuthenticationFailedException || t instanceof MailAuthenticationException) {
                return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
            }
        }
        // 3. the connection was never made: nothing was sent
        for (Throwable t : chain) {
            if (t instanceof org.eclipse.angus.mail.util.MailConnectException || t instanceof ConnectException || t instanceof UnknownHostException
                    || t instanceof NoRouteToHostException) {
                return SendResult.temporary(DeliveryReason.NO_CONNECTION);
            }
        }
        // 4. a time-out or a broken connection after the connection was made: it may have been delivered (R-1)
        for (Throwable t : chain) {
            if (t instanceof SocketTimeoutException) {
                return SendResult.permanent(DeliveryReason.TIMEOUT);
            }
        }
        for (Throwable t : chain) {
            if (t instanceof IOException) {
                return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
            }
        }
        return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
    }

    private static SendResult byCode(int code, boolean recipientError) {
        if (code >= 400 && code < 500) {
            return SendResult.temporary(DeliveryReason.PROVIDER_BUSY);
        }
        if (recipientError || (code >= 550 && code <= 553)) {
            return SendResult.permanent(DeliveryReason.ADDRESS_REFUSED);
        }
        return SendResult.permanent(DeliveryReason.PROVIDER_ERROR);
    }

    /** The error, its causes, the next exceptions of a mail exception and the failures Spring collects in a MailSendException. */
    private static List<Throwable> chainOf(Throwable error) {
        List<Throwable> out = new ArrayList<>();
        Set<Throwable> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        collect(error, out, seen);
        return out;
    }

    private static void collect(Throwable t, List<Throwable> out, Set<Throwable> seen) {
        if (t == null || out.size() > 50 || !seen.add(t)) {
            return;
        }
        out.add(t);
        if (t instanceof MailSendException m) {
            for (Exception e : m.getMessageExceptions()) {
                collect(e, out, seen);
            }
        }
        if (t instanceof MessagingException m) {
            collect(m.getNextException(), out, seen);
        }
        collect(t.getCause(), out, seen);
    }
}
