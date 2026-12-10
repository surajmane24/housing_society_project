package com.hsp.common.security;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Who is calling, taken from the database for this request (ADR-006): the person, the membership, the society, the
 * session and the permissions of the roles as they are right now. Never built from request data.
 */
public record CurrentUser(UUID personId, UUID memberId, UUID societyId, UUID sessionId, Set<Permission> permissions) {

    public CurrentUser {
        permissions = Set.copyOf(permissions);
    }

    public boolean can(Permission permission) {
        return permissions.contains(permission);
    }

    /** The logged-in user of this request. 401 when there is none (a programming error in a public endpoint). */
    public static CurrentUser require() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a != null && a.getPrincipal() instanceof CurrentUser user) {
            return user;
        }
        throw new HspException(ErrorCode.UNAUTHORIZED, "No logged-in user in this request");
    }
}
