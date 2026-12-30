package com.hsp.people.event;

import java.util.UUID;

/**
 * Published by {@code people}, in the transaction of the change, when somebody else gave a person another mobile number (F-025 AC-9.6). {@code account}
 * listens and tells the other Society Admins when the person has a committee role; {@code people} does not depend on {@code account}.
 *
 * @param changeId the row of the change in the record of actions; one change is told once (B-096)
 * @param actorMemberId the Society Admin who did it, or null for the platform operator
 */
public record LoginIdentityChangedByOther(UUID memberId, UUID actorMemberId, UUID changeId) {}
