package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.BillingSettings;
import com.hsp.billing.entity.ChargeHead;
import com.hsp.billing.entity.ChargeHeadFlat;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.billing.entity.ChargeRate;
import com.hsp.billing.repository.BillRepository;
import com.hsp.billing.repository.BillingSettingsRepository;
import com.hsp.billing.repository.ChargeHeadFlatRepository;
import com.hsp.billing.repository.ChargeHeadRepository;
import com.hsp.billing.repository.ChargeRateRepository;
import com.hsp.billing.service.BillDraft;
import com.hsp.billing.service.BillingPlanner;
import com.hsp.billing.service.LateFeeReader;
import com.hsp.billing.service.BillingPlanner.Plan;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.flat.dto.Occupancy;
import com.hsp.flat.entity.FlatUse;
import com.hsp.flat.service.FlatBillingFacts;
import com.hsp.flat.service.FlatBillingFacts.BillableFlat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * F-005 AC-1.3 (B-039, F-004 deviation B5): the nine rules of {@link BillingPlanner}, with mocks and without a database.
 */
class BillingPlannerTest {

    static final LocalDate MONTH = LocalDate.of(2026, 12, 1);
    static final LocalDate BILL_DATE = LocalDate.of(2026, 12, 1);

    BillingSettingsRepository settings = mock(BillingSettingsRepository.class);
    ChargeHeadRepository heads = mock(ChargeHeadRepository.class);
    ChargeRateRepository rates = mock(ChargeRateRepository.class);
    ChargeHeadFlatRepository headFlats = mock(ChargeHeadFlatRepository.class);
    BillRepository bills = mock(BillRepository.class);
    FlatBillingFacts facts = mock(FlatBillingFacts.class);
    LateFeeReader lateFees = mock(LateFeeReader.class);
    BillingPlanner planner = new BillingPlanner(settings, heads, rates, headFlats, bills, facts, lateFees);

    final List<ChargeHead> activeHeads = new ArrayList<>();
    final List<ChargeRate> allRates = new ArrayList<>();
    final List<ChargeHeadFlat> selected = new ArrayList<>();
    final List<BillableFlat> flats = new ArrayList<>();

    @BeforeEach
    void ready() {
        BillingSettings s = new BillingSettings();
        s.setFirstBillingMonth(LocalDate.of(2026, 4, 1));
        s.setDueDays((short) 15);
        when(settings.findFirstBy()).thenReturn(Optional.of(s));
        when(heads.findByActiveTrueOrderByDisplayOrderAscNameAsc()).thenAnswer(i -> List.copyOf(activeHeads));
        when(rates.findByChargeHeadIdIn(anyCollection())).thenAnswer(i -> List.copyOf(allRates));
        when(headFlats.findByChargeHeadIdIn(anyCollection())).thenAnswer(i -> List.copyOf(selected));
        when(bills.liveFlatIds(any(), any(), any())).thenReturn(List.of());
        when(facts.billableFlats()).thenAnswer(i -> List.copyOf(flats));
    }

    ChargeHead head(String name, ChargeMethod method, AppliesTo applies, int order) {
        ChargeHead h = new ChargeHead();
        ReflectionTestUtils.setField(h, "id", UUID.randomUUID());
        h.setName(name);
        h.setMethod(method);
        h.setAppliesTo(applies);
        h.setDisplayOrder((short) order);
        h.setActive(true);
        activeHeads.add(h);
        return h;
    }

    ChargeRate rate(ChargeHead h, LocalDate from, String residential, String commercial, String unit) {
        ChargeRate r = new ChargeRate();
        r.setChargeHeadId(h.getId());
        r.setEffectiveFrom(from);
        r.setResidentialRate(residential == null ? null : new BigDecimal(residential));
        r.setCommercialRate(commercial == null ? null : new BigDecimal(commercial));
        r.setUnitRate(unit == null ? null : new BigDecimal(unit));
        allRates.add(r);
        return r;
    }

    BillableFlat flat(String label, FlatUse use, String area, Occupancy occupancy) {
        BillableFlat f = new BillableFlat(UUID.randomUUID(), UUID.randomUUID(), label, use, new BigDecimal(area), occupancy, List.of("Owner of " + label));
        flats.add(f);
        return f;
    }

    Plan plan() {
        return planner.plan(MONTH, BILL_DATE);
    }

    static BillDraft draftOf(Plan p, BillableFlat f) {
        return p.drafts().stream().filter(d -> d.flatId().equals(f.flatId())).findFirst().orElseThrow();
    }

    @Test
    void rule1_linesAreInTheOrderOfTheHeads() {
        ChargeHead sinking = head("Sinking fund", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 2);
        ChargeHead maintenance = head("Maintenance", ChargeMethod.PER_SQFT, AppliesTo.ALL_FLATS, 1);
        ChargeHead zebra = head("Zebra", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 1);
        rate(sinking, MONTH, "100.00", "200.00", null);
        rate(maintenance, MONTH, "2.75", "5.00", null);
        rate(zebra, MONTH, "10.00", "10.00", null);
        BillableFlat f = flat("A-1", FlatUse.RESIDENTIAL, "850.00", Occupancy.OWNER_OCCUPIED);
        BillDraft d = draftOf(plan(), f);
        // order 1 before order 2; the same order by name, case-insensitive
        assertThat(d.lines()).extracting(BillDraft.LineDraft::headName).containsExactly("Maintenance", "Zebra", "Sinking fund");
        assertThat(d.lines()).extracting(BillDraft.LineDraft::amount).containsExactly(new BigDecimal("2337.50"), new BigDecimal("10.00"), new BigDecimal("100.00"));
        assertThat(d.total()).isEqualByComparingTo("2447.50");
    }

    @Test
    void rule2_aRentedOnlyHeadIsOnlyOnRentedFlats() {
        ChargeHead base = head("Maintenance", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 1);
        ChargeHead rentedOnly = head("Tenant levy", ChargeMethod.FIXED_PER_FLAT, AppliesTo.RENTED_FLATS, 2);
        rate(base, MONTH, "500.00", "500.00", null);
        rate(rentedOnly, MONTH, "250.00", "250.00", null);
        BillableFlat own = flat("A-1", FlatUse.RESIDENTIAL, "800.00", Occupancy.OWNER_OCCUPIED);
        BillableFlat rented = flat("A-2", FlatUse.RESIDENTIAL, "800.00", Occupancy.RENTED);
        BillableFlat vacant = flat("A-3", FlatUse.RESIDENTIAL, "800.00", Occupancy.VACANT);
        Plan p = plan();
        assertThat(draftOf(p, own).lines()).extracting(BillDraft.LineDraft::headName).containsExactly("Maintenance");
        assertThat(draftOf(p, rented).lines()).extracting(BillDraft.LineDraft::headName).containsExactly("Maintenance", "Tenant levy");
        assertThat(draftOf(p, vacant).lines()).hasSize(1);
        assertThat(draftOf(p, rented).total()).isEqualByComparingTo("750.00");
    }

    @Test
    void rule3_selectedFlatsPayTheirUnitsOnly() {
        ChargeHead parking = head("Parking", ChargeMethod.PER_UNIT, AppliesTo.SELECTED_FLATS, 1);
        ChargeHead base = head("Maintenance", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 2);
        rate(parking, MONTH, null, null, "500.00");
        rate(base, MONTH, "100.00", "100.00", null);
        BillableFlat two = flat("A-1", FlatUse.RESIDENTIAL, "800.00", Occupancy.OWNER_OCCUPIED);
        BillableFlat none = flat("A-2", FlatUse.RESIDENTIAL, "800.00", Occupancy.OWNER_OCCUPIED);
        ChargeHeadFlat sel = new ChargeHeadFlat();
        sel.setChargeHeadId(parking.getId());
        sel.setFlatId(two.flatId());
        sel.setUnits((short) 2);
        selected.add(sel);
        Plan p = plan();
        BillDraft d = draftOf(p, two);
        assertThat(d.lines().get(0).headName()).isEqualTo("Parking");
        assertThat(d.lines().get(0).quantity()).isEqualByComparingTo("2.00");
        assertThat(d.lines().get(0).amount()).isEqualByComparingTo("1000.00");
        assertThat(draftOf(p, none).lines()).extracting(BillDraft.LineDraft::headName).containsExactly("Maintenance");
    }

    @Test
    void rule4_anEmptyRateForAUseGivesNoLineForThatUse() {
        ChargeHead h = head("Maintenance", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 1);
        ChargeHead second = head("Commercial levy", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 2);
        rate(h, MONTH, "500.00", "900.00", null);
        rate(second, MONTH, null, "300.00", null);
        BillableFlat home = flat("A-1", FlatUse.RESIDENTIAL, "800.00", Occupancy.OWNER_OCCUPIED);
        BillableFlat shop = flat("S-1", FlatUse.COMMERCIAL, "300.00", Occupancy.OWNER_OCCUPIED);
        Plan p = plan();
        assertThat(draftOf(p, home).lines()).extracting(BillDraft.LineDraft::headName).containsExactly("Maintenance");
        assertThat(draftOf(p, shop).lines()).extracting(BillDraft.LineDraft::headName).containsExactly("Maintenance", "Commercial levy");
        assertThat(draftOf(p, shop).total()).isEqualByComparingTo("1200.00");
    }

    @Test
    void rule5_aFlatWithoutAnyLineIsSkippedAndListed() {
        ChargeHead levy = head("Commercial levy", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 1);
        rate(levy, MONTH, null, "300.00", null);
        BillableFlat home = flat("A-1", FlatUse.RESIDENTIAL, "800.00", Occupancy.OWNER_OCCUPIED);
        BillableFlat shop = flat("S-1", FlatUse.COMMERCIAL, "300.00", Occupancy.OWNER_OCCUPIED);
        Plan p = plan();
        assertThat(p.drafts()).extracting(BillDraft::flatId).containsExactly(shop.flatId());
        assertThat(p.skipped()).extracting(BillingPlanner.Skipped::flatId).containsExactly(home.flatId());
        assertThat(p.skipped().get(0).label()).isEqualTo("A-1");
    }

    @Test
    void rule6_aLineThatRoundsToZeroIsLeftOut() {
        ChargeHead tiny = head("Tiny", ChargeMethod.PER_SQFT, AppliesTo.ALL_FLATS, 1);
        ChargeHead base = head("Maintenance", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 2);
        rate(tiny, MONTH, "0.01", "0.01", null);
        rate(base, MONTH, "100.00", "100.00", null);
        BillableFlat small = flat("A-1", FlatUse.RESIDENTIAL, "0.40", Occupancy.OWNER_OCCUPIED); // 0.01 x 0.40 = 0.004 -> 0.00
        BillableFlat big = flat("A-2", FlatUse.RESIDENTIAL, "1.00", Occupancy.OWNER_OCCUPIED); // 0.01
        Plan p = plan();
        assertThat(draftOf(p, small).lines()).extracting(BillDraft.LineDraft::headName).containsExactly("Maintenance");
        assertThat(draftOf(p, big).lines()).extracting(BillDraft.LineDraft::headName).containsExactly("Tiny", "Maintenance");
        // a flat whose only line is zero is skipped, not billed for 0.00
        activeHeads.remove(base);
        Plan only = plan();
        assertThat(only.skipped()).extracting(BillingPlanner.Skipped::flatId).contains(small.flatId());
        assertThat(only.drafts()).extracting(BillDraft::flatId).containsExactly(big.flatId());
    }

    @Test
    void rule7_aTotalOverTheCapIsReportedAsAProblem() {
        ChargeHead huge = head("Huge", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 1);
        rate(huge, MONTH, "9999999.99", "9999999.99", null);
        ChargeHead extra = head("Extra", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 2);
        rate(extra, MONTH, "0.01", "0.01", null);
        BillableFlat f = flat("A-1", FlatUse.RESIDENTIAL, "800.00", Occupancy.OWNER_OCCUPIED);
        Plan p = plan();
        assertThat(p.problems()).hasSize(1);
        assertThat(p.problems().get(0).flatId()).isEqualTo(f.flatId());
        assertThat(p.problems().get(0).total()).isEqualByComparingTo("10000000.00");
        activeHeads.remove(extra);
        assertThat(plan().problems()).as("exactly the cap is allowed").isEmpty();
    }

    @Test
    void rule8_anInactiveHeadIsNeverReadOrCharged() {
        ChargeHead active = head("Maintenance", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 1);
        rate(active, MONTH, "500.00", "500.00", null);
        ChargeHead inactive = new ChargeHead();
        ReflectionTestUtils.setField(inactive, "id", UUID.randomUUID());
        inactive.setName("Old levy");
        inactive.setMethod(ChargeMethod.FIXED_PER_FLAT);
        inactive.setAppliesTo(AppliesTo.ALL_FLATS);
        inactive.setActive(false);
        rate(inactive, MONTH, "999.00", "999.00", null);
        BillableFlat f = flat("A-1", FlatUse.RESIDENTIAL, "800.00", Occupancy.OWNER_OCCUPIED);
        BillDraft d = draftOf(plan(), f);
        assertThat(d.lines()).extracting(BillDraft.LineDraft::headName).containsExactly("Maintenance");
        // the planner asks only for active heads, and only asks for rates and flats of those
        verify(rates).findByChargeHeadIdIn(argThat(ids -> ids.size() == 1 && ids.contains(active.getId())));
        // without any active head billing is not ready
        activeHeads.clear();
        assertThatThrownBy(this::plan).isInstanceOf(HspException.class).extracting(e -> ((HspException) e).code()).isEqualTo(ErrorCode.BILLING_NOT_READY);
    }

    @Test
    void rule9_theRateInForceInTheBillingMonthIsUsed() {
        ChargeHead h = head("Maintenance", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 1);
        rate(h, LocalDate.of(2026, 4, 1), "500.00", "500.00", null);
        rate(h, LocalDate.of(2026, 12, 1), "550.00", "550.00", null);   // starts in the month: used
        rate(h, LocalDate.of(2027, 1, 1), "600.00", "600.00", null);    // scheduled for later: not used
        BillableFlat f = flat("A-1", FlatUse.RESIDENTIAL, "800.00", Occupancy.OWNER_OCCUPIED);
        assertThat(draftOf(planner.plan(LocalDate.of(2026, 12, 1), BILL_DATE), f).total()).isEqualByComparingTo("550.00");
        assertThat(draftOf(planner.plan(LocalDate.of(2026, 11, 1), BILL_DATE), f).total()).isEqualByComparingTo("500.00");
        assertThat(draftOf(planner.plan(LocalDate.of(2027, 1, 1), BILL_DATE), f).total()).isEqualByComparingTo("600.00");
        verify(bills, never()).save(any());
    }

    @Test
    void aFlatBilledForTheMonthIsCountedAndNotPlannedAgain() {
        ChargeHead h = head("Maintenance", ChargeMethod.FIXED_PER_FLAT, AppliesTo.ALL_FLATS, 1);
        rate(h, MONTH, "500.00", "500.00", null);
        BillableFlat done = flat("A-1", FlatUse.RESIDENTIAL, "800.00", Occupancy.OWNER_OCCUPIED);
        flat("A-2", FlatUse.RESIDENTIAL, "800.00", Occupancy.OWNER_OCCUPIED);
        when(bills.liveFlatIds(any(), any(), any())).thenReturn(List.of(done.flatId()));
        Plan p = plan();
        assertThat(p.alreadyBilled()).isEqualTo(1);
        assertThat(p.drafts()).hasSize(1);
        assertThat(p.dueDate()).isEqualTo(BILL_DATE.plusDays(15));
        assertThat(p.grandTotal()).isEqualByComparingTo("500.00");
    }
}
