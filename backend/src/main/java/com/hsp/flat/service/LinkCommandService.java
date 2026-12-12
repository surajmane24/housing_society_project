package com.hsp.flat.service;

import com.hsp.common.security.Role;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.repository.FlatLinkRepository;
import com.hsp.people.service.ResidentAccessService;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only writer of links and tenancies (build rule G-F3-3). After every change, in the same transaction and after the flush
 * (the unique indexes fire at the flush), it calls {@link #syncRoles} so the resident roles of every person whose links changed
 * follow his current links (ADR-009, BR-8) and BR-11 ends the access of a person whose last link ended.
 */
@Service
public class LinkCommandService {

    private final FlatLinkRepository links;
    private final ResidentAccessService access;

    public LinkCommandService(FlatLinkRepository links, ResidentAccessService access) {
        this.links = links;
        this.access = access;
    }

    /**
     * Sets the resident roles of these people to those of their current links. The links must already be flushed. People in
     * {@code reactivate} were confirmed by the admin to get access back.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void syncRoles(Collection<UUID> memberIds, Set<UUID> reactivate) {
        links.flush();
        for (UUID memberId : memberIds) {
            Set<Role> roles = EnumSet.noneOf(Role.class);
            for (LinkRelation relation : links.currentRelationsOf(memberId)) {
                roles.add(relation.role());
            }
            access.applyResidentRoles(memberId, roles, reactivate.contains(memberId));
        }
    }
}
