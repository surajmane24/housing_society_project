package com.hsp.people.event;

import java.util.UUID;

/**
 * Published by {@code people} when somebody's way in is closed: deactivation, a number change. {@code auth} listens in
 * the same transaction and ends the sessions, so {@code people} does not depend on {@code auth} (design 5.1).
 */
public record AccessEnded(UUID personId, String reason) {}
