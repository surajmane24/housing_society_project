package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.BillLineSource;
import com.hsp.billing.entity.ChargeCategory;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.billing.service.ChargeCommand;
import com.hsp.billing.service.OneTimeChargePlanner;
import com.hsp.billing.service.OneTimeChargePlanner.ChargePlan;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.flat.entity.FlatUse;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.BillableFlat;
import com.hsp.flat.dto.Occupancy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** F-006 AC-1.4, 1.6, 2.6: amounts, limits and the token of a plan. */
class OneTimeChargePlannerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    private static final LocalDate DUE = LocalDate.of(2027, 1, 7);
    private final FlatBillingFacts facts = mock(FlatBillingFacts.class);
    private final OneTimeChargePlanner planner = new OneTimeChargePlanner(facts);
    private final BillableFlat a = flat("A-1", "850.00", "Asha Patil");
    private final BillableFlat b = flat("A-2", "612.75");

    private static BillableFlat flat(String label, String area, String... owners) {
        return new BillableFlat(UUID.randomUUID(), UUID.randomUUID(), label, FlatUse.RESIDENTIAL, new BigDecimal(area), Occupancy.VACANT, List.of(owners));
    }

    private static ChargeCommand command(ChargeMethod method, String rate, AppliesTo appliesTo, UUID... flats) {
        return new ChargeCommand("Lift repair", ChargeCategory.REPAIRS, null, method, new BigDecimal(rate), appliesTo, List.of(flats), DUE);
    }

    private ChargePlan plan(ChargeMethod method, String rate) {
        return planner.plan(command(method, rate, AppliesTo.ALL_FLATS), TODAY);
    }

    @Test
    void amounts() {
        when(facts.billableFlats()).thenReturn(List.of(a, b));
        assertThat(plan(ChargeMethod.PER_SQFT, "20.00").rows().getFirst().amount()).as("850.00 x 20.00").isEqualTo(new BigDecimal("17000.00"));
        ChargePlan p = plan(ChargeMethod.PER_SQFT, "12.35");
        assertThat(p.rows().get(1).amount()).as("612.75 x 12.35 = 7,567.4625").isEqualTo(new BigDecimal("7567.46"));
        assertThat(p.rows().get(1).quantity()).isEqualTo(new BigDecimal("612.75"));
        assertThat(p.total()).isEqualTo(new BigDecimal("18064.96"));
        when(facts.billableFlats()).thenReturn(List.of(flat("H-1", "0.50")));
        assertThat(plan(ChargeMethod.PER_SQFT, "0.25").total()).as("0.125 is half a paisa: up").isEqualTo(new BigDecimal("0.13"));
        when(facts.billableFlats()).thenReturn(List.of(a, b));
        ChargePlan fixed = plan(ChargeMethod.FIXED_PER_FLAT, "10000.00");
        assertThat(fixed.rows()).allSatisfy(r -> {
            assertThat(r.amount()).isEqualTo(new BigDecimal("10000.00"));
            assertThat(r.quantity()).isEqualTo(new BigDecimal("1.00"));
        });
        assertThat(fixed.total()).isEqualTo(new BigDecimal("20000.00"));
        assertThat(fixed.drafts()).allSatisfy(d -> assertThat(d.lines()).singleElement().satisfies(l -> {
            assertThat(l.source()).isEqualTo(BillLineSource.ONE_TIME_CHARGE);
            assertThat(l.headId()).isNull();
            assertThat(l.headName()).isEqualTo("Lift repair");
        }));
        assertThat(fixed.drafts().get(1).billedTo()).as("owner not recorded").isEmpty();
    }

    @Test
    void outOfRange() {
        when(facts.billableFlats()).thenReturn(List.of(a, flat("B-9", "10000.00"), flat("B-10", "20000.00")));
        HspException above = catchThrowableOfType(HspException.class, () -> plan(ChargeMethod.PER_SQFT, "1000.00"));
        assertThat(above.code()).isEqualTo(ErrorCode.CHARGE_AMOUNT_OUT_OF_RANGE);
        assertThat(above.properties()).containsEntry("flatLabel", "B-9").containsEntry("amount", "10000000.00");
        when(facts.billableFlats()).thenReturn(List.of(a, flat("C-1", "0.40")));
        HspException below = catchThrowableOfType(HspException.class, () -> plan(ChargeMethod.PER_SQFT, "0.01"));
        assertThat(below.properties()).as("0.004 rounds to 0.00 (R-4)").containsEntry("flatLabel", "C-1").containsEntry("amount", "0.00");
    }

    @Test
    void selectedFlatsKeepTheListOrderAndAnUnknownOneIsAFieldError() {
        when(facts.billableFlats()).thenReturn(List.of(a, b));
        assertThat(planner.plan(command(ChargeMethod.FIXED_PER_FLAT, "1.00", AppliesTo.SELECTED_FLATS, b.flatId(), a.flatId()), TODAY).rows()).extracting(r -> r.label()).containsExactly("A-1", "A-2");
        HspException e = catchThrowableOfType(HspException.class, () -> planner.plan(command(ChargeMethod.FIXED_PER_FLAT, "1.00", AppliesTo.SELECTED_FLATS, UUID.randomUUID()), TODAY));
        assertThat(e.violations()).singleElement().satisfies(v -> assertThat(v.messageKey()).isEqualTo("validation.flatNotFound"));
        when(facts.billableFlats()).thenReturn(List.of());
        HspException none = catchThrowableOfType(HspException.class, () -> plan(ChargeMethod.FIXED_PER_FLAT, "1.00"));
        assertThat(none.violations()).singleElement().satisfies(v -> assertThat(v.messageKey()).isEqualTo("validation.noFlats"));
    }

    /** The token says "the same flats and amounts": a new area, flat, day or text changes it, a new owner name or another order of flats does not. */
    @Test
    void theTokenChangesWithWhatIsChargedAndNotWithNames() {
        when(facts.billableFlats()).thenReturn(List.of(a, b));
        String token = plan(ChargeMethod.PER_SQFT, "20.00").token();
        assertThat(token).matches("[0-9a-f]{64}").isEqualTo(plan(ChargeMethod.PER_SQFT, "20.00").token());
        assertThat(plan(ChargeMethod.PER_SQFT, "20.01").token()).isNotEqualTo(token);
        assertThat(planner.plan(command(ChargeMethod.PER_SQFT, "20.00", AppliesTo.ALL_FLATS), TODAY.plusDays(1)).token()).isNotEqualTo(token);
        BillableFlat renamed = new BillableFlat(a.flatId(), a.wingId(), a.label(), a.use(), a.area(), a.occupancy(), List.of("New Owner"));
        when(facts.billableFlats()).thenReturn(List.of(b, renamed));
        assertThat(plan(ChargeMethod.PER_SQFT, "20.00").token()).isEqualTo(token);
        BillableFlat larger = new BillableFlat(a.flatId(), a.wingId(), a.label(), a.use(), new BigDecimal("850.01"), a.occupancy(), a.ownerNames());
        when(facts.billableFlats()).thenReturn(List.of(larger, b));
        assertThat(plan(ChargeMethod.PER_SQFT, "20.00").token()).isNotEqualTo(token);
        when(facts.billableFlats()).thenReturn(List.of(a));
        assertThat(plan(ChargeMethod.PER_SQFT, "20.00").token()).isNotEqualTo(token);
    }
}
