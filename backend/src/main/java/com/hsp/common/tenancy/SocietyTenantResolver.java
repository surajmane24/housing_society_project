package com.hsp.common.tenancy;

import java.util.UUID;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.stereotype.Component;

/**
 * Tells Hibernate which society the session belongs to. Every query and every load-by-id on a {@code @TenantId}
 * entity then carries {@code society_id = ?} (ADR-005). No society in context resolves to {@link SocietyContext#NO_SOCIETY},
 * which matches no rows: fail closed.
 */
@Component
public class SocietyTenantResolver implements CurrentTenantIdentifierResolver<UUID> {

    @Override
    public UUID resolveCurrentTenantIdentifier() {
        UUID id = SocietyContext.current();
        return id != null ? id : SocietyContext.NO_SOCIETY;
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }

    @Override
    public boolean isRoot(UUID tenantId) {
        return SocietyContext.PLATFORM.equals(tenantId);
    }
}
