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

    java.util.List<Payment> findByModeAndReferenceAndStatus(com.hsp.billing.entity.PaymentMode mode, String reference, com.hsp.billing.entity.PaymentStatus status);

    java.util.List<Payment> findByModeAndChequeNumberAndStatus(com.hsp.billing.entity.PaymentMode mode, String chequeNumber, com.hsp.billing.entity.PaymentStatus status);

    /** What the sum above the payments list needs of a payment. */
    interface Summed {
        java.math.BigDecimal getAmount();
    }
}
