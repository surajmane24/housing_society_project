package com.hsp.people.service;

import com.hsp.common.error.ForbiddenException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.security.RolePermissions;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.repository.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The second look at the caller of a change (F-003 design 3, 5.3). The request was let in on the permissions that were true
 * when it started; another admin may have deactivated the caller or taken a role while this request waited for the society
 * lock. So every write calls this <b>after</b> {@code SocietyService.lock}: it reads the caller's membership again and
 * checks that he is still active and that his roles, as they are now, still give the permission of the endpoint (the same
 * rule as F-002 {@code activeAdmin}, for any permission). The other features call this service; they never read members, so it
 * returns nothing (F-003 O-F3-3: the caller's entity never leaves the people module).
 */
@Service
public class CallerCheck {

    private final MemberRepository members;

    public CallerCheck(MemberRepository members) {
        this.members = members;
    }

    /** Needs the transaction of the change, with the society lock already taken. 403 when the caller no longer qualifies. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireStillAllowed(CurrentUser caller, Permission needed) {
        Member me = members.findById(caller.memberId()).orElseThrow(() -> new ForbiddenException("The caller is gone"));
        if (me.getStatus() != MemberStatus.ACTIVE || !RolePermissions.of(me.getRoles()).contains(needed)) {
            throw new ForbiddenException("The caller no longer has " + needed);
        }
    }
}
