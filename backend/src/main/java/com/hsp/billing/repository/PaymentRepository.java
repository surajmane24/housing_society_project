package com.hsp.billing.repository;

import com.hsp.billing.entity.Payment;
import com.hsp.common.entity.HspRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface PaymentRepository extends HspRepository<Payment, UUID>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Payment> {

    Optional<Payment> findByRequestKey(UUID requestKey);

    boolean existsByFlatId(UUID flatId);

    /** The modes are asked for by name, so that the index on them is used. */
    java.util.List<Payment> findByModeInAndReferenceInAndStatus(java.util.Collection<com.hsp.billing.entity.PaymentMode> modes, java.util.Collection<String> references,
            com.hsp.billing.entity.PaymentStatus status);

    java.util.List<Payment> findByChequeNumberInAndStatus(java.util.Collection<String> chequeNumbers, com.hsp.billing.entity.PaymentStatus status);

    java.util.List<Payment> findByFlatIdInAndReceivedOnBetweenAndStatus(java.util.Collection<UUID> flatIds, java.time.LocalDate from, java.time.LocalDate to,
            com.hsp.billing.entity.PaymentStatus status);

    java.util.List<Payment> findByModeAndChequeNumberAndStatus(com.hsp.billing.entity.PaymentMode mode, String chequeNumber, com.hsp.billing.entity.PaymentStatus status);

    /** What the sum above the payments list needs of a payment. */
    interface Summed {
        java.math.BigDecimal getAmount();
    }
}
