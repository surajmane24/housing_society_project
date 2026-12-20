package com.hsp.billing.repository;

import com.hsp.billing.entity.Payment;
import com.hsp.common.entity.HspRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface PaymentRepository extends HspRepository<Payment, UUID> {

    Optional<Payment> findByRequestKey(UUID requestKey);

    boolean existsByFlatId(UUID flatId);
}
