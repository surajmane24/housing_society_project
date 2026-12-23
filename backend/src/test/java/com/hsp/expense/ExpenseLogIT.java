package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.FaultyObjectStore.Call;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.notification.NotificationTestSupport;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

/** F-007 AC-9.6, 2.5, 2.8: after every action and every error the log has no vendor, text, amount, file name, file content or storage address. */
@ExtendWith(OutputCaptureExtension.class)
class ExpenseLogIT extends ExpenseApiSupport {

    @Autowired NotificationTestSupport nts;

    @Test
    void theLogSaysNothingAboutAnExpense(CapturedOutput output) throws Exception {
        LoggedIn a = colleague(treasurer(), "Quentin Zorander", Role.TREASURER);
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        String file = read(upload(a, "Ramesh salary.pdf", "application/pdf", TestPhotos.pdf("pdfcontentQQ")).andExpect(status().isCreated()), "$.id");
        refused(upload(a, "Ramesh photo.jpg", "image/jpeg", "<html>pdfcontentQQ</html>".getBytes(StandardCharsets.UTF_8)), 422, "FILE_REFUSED");
        Object[] secret = {"vendor", "Secretvendor Ltd", "description", "descriptionQQ", "billNumber", "BILLNRX1", "paymentReference", "REFERX1", "amount", "7654321.09", "fileIds", List.of(file)};
        String key = UUID.randomUUID().toString();
        String id = read(create(a, key, form(secret)).andExpect(status().isCreated()), "$.id");
        create(b, key, form(secret)).andExpect(status().isConflict());
        create(a, form("vendor", "=Secretvendor", "description", "descriptionQQ\u202E", "amount", "7654321.091", "billNumber", "BILLNRX".repeat(9))).andExpect(status().isBadRequest());
        create(a, form("vendor", "Secretvendor", "amount", "7654321.09e1", "category", "descriptionQQ")).andExpect(status().isBadRequest());
        send(a, post(API).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content("{\"vendor\":\"Secretvendor\", descriptionQQ")).andExpect(status().isBadRequest());
        send(a, get(API).param("search", "Secretvendor")).andExpect(status().isOk());
        send(a, get(API).param("search", "Secretvendor").param("month", "descriptionQQ")).andExpect(status().isBadRequest());
        fetch(a, API + "/" + id).andExpect(status().isOk());
        fetch(a, "/api/v1/expense-summary").andExpect(status().isOk());
        download(a, id, file).andExpect(status().isOk());
        change(a, id, 9, secret).andExpect(status().isConflict());
        approval(a, true);
        change(a, id, 0, secret).andExpect(status().isOk());
        refused(change(b, id, 1, secret), 409, "EXPENSE_SENDER_ONLY");
        reject(a, id, 1, "secretreasonXY").andExpect(status().isConflict());
        reject(b, id, 9, "secretreasonXY").andExpect(status().isConflict());
        reject(b, id, 1, "secretreasonXY\u202E").andExpect(status().isBadRequest());
        reject(b, id, 1, "secretreasonXY").andExpect(status().isOk());
        change(a, id, 2, secret).andExpect(status().isOk());
        approve(b, id, 3).andExpect(status().isOk());
        nts.process(a.society().getId());
        assertThat(nts.inboxOf(a.member().getId())).as("the messages were made while the log was watched").hasSize(2);
        store.failOn(Call.GET, Call.PUT);
        download(a, id, file).andExpect(status().isServiceUnavailable());
        upload(a, "Ramesh salary.pdf", "application/pdf", TestPhotos.pdf("pdfcontentQQ")).andExpect(status().isServiceUnavailable());
        store.repair();
        cancel(a, id, 4, "secretreasonXY").andExpect(status().isOk());
        cancel(a, id, 5, "secretreasonXY").andExpect(status().isConflict());
        String log = output.getAll();
        assertThat(log).contains("request completed");
        for (String s : new String[] {"Secretvendor", "descriptionQQ", "BILLNRX", "REFERX", "7654321", "Ramesh", "pdfcontentQQ", "secretreasonXY", "Zorander", "expense-" + today(), "X-Amz-Signature"}) {
            assertThat(log).as("the log must not contain %s", s).doesNotContain(s);
        }
    }
}
