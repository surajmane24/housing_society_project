package com.hsp.billing;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Test helper of the payment tests: JSON bodies and calls with the Idempotency-Key header. */
public class PaymentsApi extends BillingApi {

    public PaymentsApi(MockMvc mvc) {
        super(mvc);
    }

    public static String upi(String flat, String amount, String reference) {
        return form(flat, amount, "UPI", LocalDate.now(), reference, null, null, null, "Asha Patil", null);
    }

    public static String form(String flat, String amount, String mode, LocalDate receivedOn, String reference, String chequeNumber, LocalDate chequeDate, String bank,
            String payer, String remark) {
        return "{\"flatId\":\"" + flat + "\",\"amount\":" + (amount == null ? "null" : "\"" + amount + "\"") + ",\"mode\":\"" + mode + "\",\"receivedOn\":\"" + receivedOn + "\",\"reference\":"
                + q(reference) + ",\"chequeNumber\":" + q(chequeNumber) + ",\"chequeDate\":" + (chequeDate == null ? "null" : "\"" + chequeDate + "\"") + ",\"bankName\":" + q(bank)
                + ",\"receivedFrom\":" + q(payer) + ",\"remark\":" + q(remark) + ",\"confirmDuplicateReference\":false}";
    }

    public ResultActions pay(LoggedIn who, String key, String body) throws Exception {
        return mvc().perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/payments").header("Authorization", who.bearer()).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /** A new key every time: the common case of "record this payment once". */
    public ResultActions pay(LoggedIn who, String body) throws Exception {
        return pay(who, UUID.randomUUID().toString(), body);
    }

    public String paymentId(LoggedIn who, String flat, String amount, String reference) throws Exception {
        return read(pay(who, upi(flat, amount, reference)).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated()), "$.payment.id");
    }
}
