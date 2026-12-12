package com.hsp.flat.entity;

import com.hsp.common.security.Role;

/** How a person belongs to a flat (F-003 BR-4, BR-8). The resident role of the person follows from his current links. */
public enum LinkRelation {
    OWNER(Role.OWNER),
    TENANT(Role.TENANT),
    FAMILY(Role.FAMILY_MEMBER);

    private final Role role;

    LinkRelation(Role role) {
        this.role = role;
    }

    /** The resident role a current link of this relation gives (BR-8). */
    public Role role() {
        return role;
    }
}
