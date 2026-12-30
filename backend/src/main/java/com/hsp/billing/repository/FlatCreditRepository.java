package com.hsp.billing.repository;

import com.hsp.billing.entity.CreditKind;
import com.hsp.billing.entity.FlatCredit;
import com.hsp.common.entity.HspRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface FlatCreditRepository extends HspRepository<FlatCredit, UUID> {

    /** Credits of these flats that still have money: not voided, remaining above zero. */
    @Query("select c from FlatCredit c where c.flatId in :flatIds and c.voidedAt is null and c.remaining > 0")
    List<FlatCredit> openCredits(@Param("flatIds") Collection<UUID> flatIds);

    /** The advance of every flat that has one: pairs of flat id and the money left (D-6). */
    @Query("select c.flatId, sum(c.remaining) from FlatCredit c where c.voidedAt is null and c.remaining > 0 group by c.flatId")
    List<Object[]> advancePerFlat();

    Optional<FlatCredit> findByPaymentId(UUID paymentId);

    List<FlatCredit> findByOpeningBalanceIdIn(Collection<UUID> openingBalanceIds);

    List<FlatCredit> findByKindAndVoidedAtIsNull(CreditKind kind);

    boolean existsByFlatId(UUID flatId);
}
