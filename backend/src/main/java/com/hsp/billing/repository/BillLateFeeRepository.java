package com.hsp.billing.repository;

import com.hsp.billing.entity.BillLateFee;
import com.hsp.common.entity.HspRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface BillLateFeeRepository extends HspRepository<BillLateFee, UUID> {

    /** The breakdown of the late-fee lines of these bills (they are the HOLDERS), oldest late bill first. */
    List<BillLateFee> findByBillIdInOrderByLateBillNumberAsc(Collection<UUID> billIds);

    /** Where the late fee of these bills was charged (they are the LATE bills). */
    List<BillLateFee> findByLateBillIdIn(Collection<UUID> lateBillIds);

    /** What was charged for each late bill on bills that are still live; waived fees count too: the third query of a run (F-005 design 5.4). */
    @Query("select l.lateBillId as lateBillId, sum(l.amount) as amount from BillLateFee l, Bill h where h.id = l.billId and h.status = :issued group by l.lateBillId")
    List<Charged> alreadyCharged(@Param("issued") com.hsp.billing.entity.BillStatus issued);

    interface Charged {
        UUID getLateBillId();

        java.math.BigDecimal getAmount();
    }
}
