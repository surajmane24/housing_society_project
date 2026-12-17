# ADR-009: Resident roles follow flat links
**Status:** Accepted · **Date:** 2026-12-12 · **Author:** architect · **Feature:** F-003 · **Changes:** F-002 people API and `society_member` (F-003 design 3.9, 4.3) · **Does not change:** stack, login path, ADR-006 sessions

## Context
In F-002 an admin sets the roles Owner, Tenant and Family member by hand, with a free flat label. F-003 adds real flats and links (who belongs to which flat, from when to when). The product owner decided (F-003 Q4, Q7): resident roles follow the links, and a person whose last link ends and who has no committee role loses access at once. People invited in F-002 must keep their access until an admin links them (Q15, AC-10.4).

## Decision
1. **Roles stay stored in `society_member.roles`.** The login check (`AccessDirectory.loadAccess`) and the session check on every request read the same row as before. Links are never read at login.
2. **One writer.** `ResidentAccessService` (in `com.hsp.people.service`) is the only code that changes roles and status because of links: `roles = committee roles ∪ resident roles from the current links`. An empty result for an Active or Invited person means status Deactivated, an audit row and the `AccessEnded` event (sessions end with the next request). A build rule allows `Member.setRoles`, `setStatus` and `setRolesFollowLinks` only in `com.hsp.people.service`.
3. **The link module calls it in the same transaction**, after the link change is flushed. A build rule allows the write methods of the link and tenancy repositories only in `LinkCommandService`, so no path forgets the call (the import uses the same service).
4. **People not yet linked** carry `roles_follow_links = false` (new column, default false for every F-002 row). Their roles are not recomputed until the first link. "Not linked to a flat" = a resident role and `roles_follow_links = false`.
5. **Committee roles are set by hand** as in F-002. The people API accepts only committee roles from now on; resident roles come from the flat screens.
6. **No cycle between modules.** The flat module depends on the people service. The people module needs flat labels for its screens; it defines a port `ResidenceLookup`, implemented by the flat module.
7. **Lock order.** Every link change takes the society row lock first (`SocietyService.lock`), like every people change (F-002 design 5.5).
8. **The roles check** of `society_member` allows an empty role list only for status `DEACTIVATED`.

## Why not compute roles from the links at every request
A join over `flat_link` on the hottest path, a second place that decides access, and every F-002 test of the login path would change. Storing the result keeps one place that decides (point 2) and one place that reads (point 1).

## Consequences
- A bug that changes links without the service would leave wrong roles: the build rule of point 3 and the integration tests of BR-8 and BR-11 guard it.
- F-002 BR-11 (the last active admin) is untouched: a move-out never removes a committee role.
- **For F-024:** the new tables `wing`, `flat`, `tenancy`, `flat_link` are society tables with composite foreign keys `(parent_id, society_id)`, so they need no exception in the row-level policy. `Person` and `Society` stay the open question already recorded for F-024.
