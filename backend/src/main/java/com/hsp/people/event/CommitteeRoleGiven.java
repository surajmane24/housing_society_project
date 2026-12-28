package com.hsp.people.event;

import java.util.UUID;

/**
 * Published by {@code people}, in the transaction of the change, when a person got a committee role he did not have (B-096). {@code account} listens: the other
 * Society Admins are told now about a change of his login address or number that somebody made shortly before.
 */
public record CommitteeRoleGiven(UUID memberId) {}
