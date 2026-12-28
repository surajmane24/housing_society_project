package com.hsp.notification.email;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.ops.OperatorMail;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.notification.MailpitSupport;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.email.MailBudget.Place;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

/** B-073, AC-B073.4, .6: the warning as it arrives, and its places: 20 a day of its own, none of a login code. */
class OperatorMailIT extends MailpitSupport {

    @Autowired OperatorMail mail;
    @Autowired MailBudget budget;
    private final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        owner.update("delete from mail_daily_count");
    }

    @Test
    void theMailIsPlainEnglishAndSaysWhyItCame() throws Exception {
        assertThat(mail.send("operator-1@hsp.test", "HSP warning: the memory is almost full", "Server server-1 uses 1600 of 1712 MB.\n\nSee README."))
                .isEqualTo(OperatorMail.Result.ACCEPTED);
        JsonNode m = mailsTo("operator-1@hsp.test", 5_000).getFirst();
        assertThat(m.get("Subject").asString()).isEqualTo("HSP warning: the memory is almost full");
        assertThat(m.get("Text").asString()).contains("Server server-1 uses 1600 of 1712 MB.").contains("HSP_OPERATOR_EMAIL");
    }

    @Test
    void twentyADayAndNoPlaceOfALoginCode() {
        for (int i = 0; i < 20; i++) {
            assertThat(mail.takePlace()).isTrue();
        }
        assertThat(mail.takePlace()).isFalse();
        assertThat(owner.queryForList("select distinct mail_class from mail_daily_count", String.class)).containsExactly("OPERATOR");
        assertThat(owner.queryForObject("select sum(sent) from mail_daily_count", Integer.class)).isEqualTo(20);
        assertThat(budget.take(MailClass.LOGIN, java.util.UUID.randomUUID())).isEqualTo(Place.TAKEN);
    }

    @Test
    void anAddressThatIsNoneIsNotTried() {
        assertThat(mail.send("a@hsp.test\r\nBcc: b@hsp.test", "x", "y")).isEqualTo(OperatorMail.Result.NOT_SENT);
    }
}
