package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.billing.entity.*;
import com.hsp.billing.repository.*;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.FlatApi;
import com.hsp.flat.entity.FlatUse;
import com.hsp.society.entity.AreaBasis;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** T-5: every billing entity is saved and read back as the application role under row-level security. */
class BillingEntitiesIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired TransactionTemplate tx;
    @Autowired BillingSettingsRepository settings;
    @Autowired ChargeHeadRepository heads;
    @Autowired ChargeRateRepository rates;
    @Autowired ChargeHeadFlatRepository headFlats;
    @Autowired BillRunRepository runs;
    @Autowired BillRunSkipRepository skips;
    @Autowired BillSequenceRepository sequences;
    @Autowired BillRepository bills;
    @Autowired BillLineRepository lines;

    private static final LocalDate MONTH = LocalDate.of(2026, 12, 1);

    @Test
    void everyEntityIsSavedAndReadBackAndABillKeepsItsLinesAndNames() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        FlatApi api = new FlatApi(mvc);
        UUID wing = UUID.fromString(api.wing(admin, "EN"));
        UUID flat = UUID.fromString(api.flat(admin, wing.toString(), "101"));
        UUID society = admin.society().getId();
        UUID[] ids = SocietyContext.runAs(society, () -> tx.execute(s -> {
            BillingSettings bs = new BillingSettings();
            bs.setAutoBilling(true);
            bs.setFirstBillingMonth(MONTH);
            bs.setBillDay((short) 5);
            bs.setDueDays((short) 15);
            bs.setBillNote("Line one\nLine two");
            settings.saveAndFlush(bs);
            ChargeHead h = new ChargeHead();
            h.setName("Maintenance");
            h.setMethod(ChargeMethod.PER_SQFT);
            h.setAppliesTo(AppliesTo.ALL_FLATS);
            h.setDisplayOrder((short) 1);
            h.setActive(true);
            heads.saveAndFlush(h);
            ChargeRate r = new ChargeRate();
            r.setChargeHeadId(h.getId());
            r.setEffectiveFrom(MONTH);
            r.setResidentialRate(new BigDecimal("2.75"));
            rates.saveAndFlush(r);
            ChargeHeadFlat hf = new ChargeHeadFlat();
            hf.setChargeHeadId(h.getId());
            hf.setFlatId(flat);
            hf.setUnits((short) 2);
            headFlats.saveAndFlush(hf);
            BillRun run = new BillRun();
            run.setBillingMonth(MONTH);
            run.setTriggerKind(BillRunTrigger.SYSTEM);
            run.setStartedAt(Instant.now());
            run.setFinishedAt(Instant.now());
            run.setStatus(BillRunStatus.DONE);
            run.setBillsMade(1);
            run.setTotal(new BigDecimal("2337.50"));
            runs.saveAndFlush(run);
            BillRunSkip skip = new BillRunSkip();
            skip.setBillRunId(run.getId());
            skip.setFlatId(flat);
            skip.setFlatLabel("EN-101");
            skip.setReason(SkipReason.NOTHING_TO_CHARGE);
            skips.saveAndFlush(skip);
            BillSequence seq = new BillSequence();
            seq.setFinancialYear("2026-27");
            seq.setLastNumber(1);
            sequences.saveAndFlush(seq);
            Bill b = new Bill();
            b.setBillRunId(run.getId());
            b.setFlatId(flat);
            b.setWingId(wing);
            b.setFlatLabel("EN-101");
            b.setFlatUse(FlatUse.RESIDENTIAL);
            b.setArea(new BigDecimal("850.00"));
            b.setAreaBasis(AreaBasis.CARPET);
            b.setBillingMonth(MONTH);
            b.setFinancialYear("2026-27");
            b.setNumberInYear(1);
            b.setBillNumber("2026-27/000001");
            b.setBillDate(MONTH);
            b.setDueDate(MONTH.plusDays(15));
            b.setBilledTo(List.of("Asha Rao", "Ravi Rao"));
            b.setTotal(new BigDecimal("2337.50"));
            BillLine l = new BillLine();
            l.setLineNo((short) 1);
            l.setChargeHeadId(h.getId());
            l.setHeadName("Maintenance");
            l.setMethod(ChargeMethod.PER_SQFT);
            l.setRate(new BigDecimal("2.75"));
            l.setQuantity(new BigDecimal("850.00"));
            l.setAmount(new BigDecimal("2337.50"));
            b.addLine(l);
            bills.saveAndFlush(b);
            return new UUID[] {b.getId(), h.getId()};
        }));
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            Bill b = bills.findWithLinesById(ids[0]).orElseThrow();
            assertThat(b.getBilledTo()).containsExactly("Asha Rao", "Ravi Rao");
            assertThat(b.getLines()).hasSize(1);
            assertThat(b.getLines().get(0).getAmount()).isEqualByComparingTo("2337.50");
            assertThat(b.getStatus()).isEqualTo(BillStatus.ISSUED);
            assertThat(bills.liveFlatIds(MONTH, BillKind.MONTHLY, BillStatus.ISSUED)).containsExactly(flat);
            assertThat(bills.latestMonth(BillKind.MONTHLY)).contains(MONTH);
            assertThat(lines.existsByChargeHeadId(ids[1])).isTrue();
            assertThat(settings.findFirstBy().orElseThrow().getBillNote()).isEqualTo("Line one\nLine two");
            assertThat(heads.countByActiveTrue()).isEqualTo(1);
            assertThat(rates.findByChargeHeadIdOrderByEffectiveFromDesc(ids[1])).hasSize(1);
            assertThat(headFlats.findByChargeHeadId(ids[1])).hasSize(1);
            assertThat(sequences.findBySeriesAndFinancialYear(com.hsp.billing.entity.SeriesKind.BILL, "2026-27").orElseThrow().getLastNumber()).isEqualTo(1);
            return null;
        }));
        // another society sees none of it
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        SocietyContext.runAs(other.society().getId(), () -> tx.execute(s -> {
            assertThat(bills.findAll()).isEmpty();
            assertThat(heads.findAll()).isEmpty();
            assertThat(bills.latestMonth(BillKind.MONTHLY)).isEmpty();
            return null;
        }));
        // a cancelled bill keeps its number and cannot be cancelled twice
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            Bill b = bills.findById(ids[0]).orElseThrow();
            b.cancel("Wrong area", Instant.now(), null);
            bills.saveAndFlush(b);
            return null;
        }));
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            Bill b = bills.findById(ids[0]).orElseThrow();
            assertThat(b.getStatus()).isEqualTo(BillStatus.CANCELLED);
            assertThat(b.getBillNumber()).isEqualTo("2026-27/000001");
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> b.cancel("again", Instant.now(), null))
                    .isInstanceOf(com.hsp.common.error.HspException.class);
            return null;
        }));
    }
}
