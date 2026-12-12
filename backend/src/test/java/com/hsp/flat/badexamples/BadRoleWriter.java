package com.hsp.flat.badexamples;

import com.hsp.common.security.Role;
import com.hsp.people.entity.Member;
import java.util.Set;

/** G-F3-2: a flat service that sets the roles of a member itself instead of calling the resident access service. */
public class BadRoleWriter {
    public void giveOwner(Member member) {
        member.setRoles(Set.of(Role.OWNER));
    }
}
