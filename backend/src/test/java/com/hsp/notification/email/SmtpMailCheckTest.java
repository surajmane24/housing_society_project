package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hsp.common.contact.EmailAddress;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.MailCheck;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.template.TemplateRenderer;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** F-025 AC-10.5: what the operator command mail-check says, without a mail server. The way through a real one is in {@code OperatorCommandIT}. */
class SmtpMailCheckTest {

    private static final EmailAddress TO = EmailAddress.of("operator@example.in");

    private final SmtpMail smtp = mock(SmtpMail.class);
    private final MailBudget budget = mock(MailBudget.class);
    private final TemplateRenderer texts = mock(TemplateRenderer.class);
    private final MailCheck check = new SmtpMailCheck(smtp, budget, texts);

    @BeforeEach
    void allFine() {
        when(texts.plainText(any(), any(), any())).thenReturn("text");
        when(smtp.offReason()).thenReturn(Optional.empty());
        when(budget.take(MailClass.ACCOUNT, MailBudgetStore.INSTALLATION)).thenReturn(MailBudget.Place.TAKEN);
        when(smtp.send(any(), any())).thenReturn(new SmtpMail.Sent(SendResult.accepted(), null));
    }

    @Test
    void acceptedIsSaidWhenTheMailServerTookIt() {
        assertThat(check.send(TO)).isEqualTo(new MailCheck.Result(true, null));
        verify(budget).take(MailClass.ACCOUNT, MailBudgetStore.INSTALLATION);
    }

    @Test
    void theKindOfErrorIsNamedWithoutTheAddress() {
        when(smtp.send(any(), any())).thenReturn(new SmtpMail.Sent(SendResult.temporary(DeliveryReason.PROVIDER_BUSY), "MailSendException"));
        MailCheck.Result result = check.send(TO);
        assertThat(result.accepted()).isFalse();
        assertThat(result.problem()).isEqualTo("PROVIDER_BUSY, MailSendException");
    }

    @Test
    void nothingIsSentWhenMailIsOffOrTheLimitIsReached() {
        when(budget.take(any(), any())).thenReturn(MailBudget.Place.INSTALLATION_LIMIT);
        assertThat(check.send(TO).problem()).contains("daily limit");
        when(smtp.offReason()).thenReturn(Optional.of("no mail host"));
        assertThat(check.send(TO).problem()).contains("no mail host");
        verify(smtp, never()).send(any(), any());
    }
}
