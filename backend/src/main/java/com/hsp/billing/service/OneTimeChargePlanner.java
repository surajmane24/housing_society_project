package com.hsp.billing.service;

import com.hsp.billing.dto.ChargePreviewFlat;
import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.BillLineSource;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.billing.service.BillDraft.LineDraft;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.HspException;
import com.hsp.common.web.RequestKeys;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.BillableFlat;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Plans a one-time charge (F-006 design 5.3): which flats, which amount each, the total, and the token that says "this is what you saw".
 * Reads only. The preview shows the plan; {@code OneTimeChargeIssuer} issues it. It needs no billing settings, first month or heads (BR-14).
 */
@Service
public class OneTimeChargePlanner {

    private static final BigDecimal ONE = new BigDecimal("1.00");

    /** @param rows the same flats as {@code drafts}, for the preview, in the order of wing and flat number */
    public record ChargePlan(LocalDate chargeDate, LocalDate dueDate, List<BillDraft> drafts, List<ChargePreviewFlat> rows, BigDecimal total, String token) {}

    private final FlatBillingFacts facts;

    public OneTimeChargePlanner(FlatBillingFacts facts) {
        this.facts = facts;
    }

    /**
     * @throws HspException {@code VALIDATION_FAILED}, or {@code CHARGE_AMOUNT_OUT_OF_RANGE} with the first such flat in list order (AC-1.6, R-4)
     */
    @Transactional(readOnly = true)
    public ChargePlan plan(ChargeCommand c, LocalDate today) {
        PaymentRules.require(OneTimeChargeRules.validate(c, today, ""));
        List<BillDraft> drafts = new ArrayList<>();
        List<ChargePreviewFlat> rows = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (BillableFlat f : flats(c)) {
            BigDecimal quantity = c.method() == ChargeMethod.FIXED_PER_FLAT ? ONE : f.area();
            BigDecimal amount = ChargeCalculator.amount(c.method(), c.rate(), quantity);
            if (amount.compareTo(OneTimeChargeRules.MIN) < 0 || amount.compareTo(BillingPlanner.MAX_TOTAL) > 0) {
                throw new HspException(ErrorCode.CHARGE_AMOUNT_OUT_OF_RANGE, "The amount of a flat is out of range", List.of(), f.label())
                        .with("flatLabel", f.label()).with("amount", amount.toPlainString());
            }
            drafts.add(new BillDraft(f.flatId(), f.wingId(), f.label(), f.use(), f.area(), f.ownerNames(),
                    List.of(new LineDraft(null, c.title(), c.method(), c.rate(), quantity, amount, BillLineSource.ONE_TIME_CHARGE))));
            rows.add(new ChargePreviewFlat(f.flatId(), f.label(), f.ownerNames(), c.method(), c.rate(), quantity, amount));
            total = total.add(amount);
        }
        return new ChargePlan(today, c.dueDate(), drafts, rows, total, token(c, today, drafts));
    }

    /** All live flats, or the selected ones; both from the one bulk read, so another society's or a deleted flat is simply not there. */
    private List<BillableFlat> flats(ChargeCommand c) {
        List<BillableFlat> all = facts.billableFlats();
        if (c.appliesTo() == AppliesTo.ALL_FLATS) {
            if (all.isEmpty()) {
                PaymentRules.require(List.of(new FieldViolation("appliesTo", "validation.noFlats")));
            }
            return all;
        }
        Set<UUID> wanted = new HashSet<>(c.flatIds());
        List<BillableFlat> chosen = all.stream().filter(f -> wanted.contains(f.flatId())).toList();
        if (chosen.size() != wanted.size()) {
            PaymentRules.require(List.of(new FieldViolation("flatIds", "validation.flatNotFound")));
        }
        return chosen;
    }

    /**
     * The form, the charge date and every flat with its area and amount, in flat id order (design 5.3). Owner names are not part of it: a changed
     * name does not block the issue. The token is no secret; the server always plans again and compares.
     */
    private static String token(ChargeCommand c, LocalDate chargeDate, List<BillDraft> drafts) {
        List<Object> parts = new ArrayList<>();
        Collections.addAll(parts, "v1", chargeDate, c.dueDate(), c.title(), c.category(), c.description() == null ? "" : c.description(), c.method(),
                c.rate().setScale(2, RoundingMode.UNNECESSARY).toPlainString(), c.appliesTo());
        drafts.stream().sorted(Comparator.comparing(BillDraft::flatId)).forEach(d -> {
            parts.add(d.flatId());
            parts.add(d.area().toPlainString());
            parts.add(d.total().toPlainString());
        });
        return RequestKeys.sha256(parts.toArray());
    }
}
