package com.hsp.billing.repository;

import com.hsp.billing.entity.DueKind;
import com.hsp.billing.entity.FlatDue;
import com.hsp.common.entity.HspRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface FlatDueRepository extends HspRepository<FlatDue, UUID> {

    /** Dues of these flats that still need money: not voided, outstanding above zero. */
    @Query("select d from FlatDue d where d.flatId in :flatIds and d.voidedAt is null and d.outstanding > 0")
    List<FlatDue> openDues(@Param("flatIds") Collection<UUID> flatIds);

    List<FlatDue> findByBillIdIn(Collection<UUID> billIds);

    Optional<FlatDue> findByOpeningBalanceId(UUID openingBalanceId);

    List<FlatDue> findByKindAndVoidedAtIsNull(DueKind kind);

    boolean existsByFlatId(UUID flatId);

    /** Sum of what is still unpaid on these bills (live dues only). */
    @Query("select coalesce(sum(d.outstanding), 0) from FlatDue d where d.billId in :billIds and d.voidedAt is null")
    java.math.BigDecimal outstandingOfBills(@Param("billIds") Collection<UUID> billIds);
}
