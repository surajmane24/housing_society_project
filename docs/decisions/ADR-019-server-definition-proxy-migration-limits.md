# ADR-019: The first definition of a server: proxy, migration step, request limits
**Status:** Accepted (defaults applied, product owner to review) · **Date:** 2026-12-28 · **Author:** architect · **Round:** Phase 1 phase-end fix round, B-004, B-030 · **Design:** `docs/phases/P1-core/02-design.md` (A-2, A-3, A-5, sections 5.2, 5.3)

## Context
Until now HSP ran only on a developer's computer. The API listened on its own port, the migrations ran inside the start of the application with the name and password of the table owner, and the repository held no definition of a server. Before other people can reach a server, B-004 and B-030 ask for: TLS and HSTS, the API reachable only through a proxy, the real network address of the caller (every limit of ADR-006 per address rests on it), a time limit above the 120 s of an export, limits for heavy requests that hold with two servers, a table owner without superuser rights whose password the running application does not hold. No hosting provider is chosen, so nothing may depend on one.

## Decision
1. **The definition is a set of containers** in `infra/server/` (a compose file with an `.env` file). It needs a Linux host with a container engine and nothing of a provider. Only the proxy publishes ports. No secret, no domain and no address of a server is in the repository.
2. **Proxy: Caddy 2** (Apache-2.0). It ends TLS for the web host and the API host, fetches and renews its certificates itself (for a test: its own local authority, `tls internal`), redirects HTTP, sends `Strict-Transport-Security: max-age=31536000`, refuses bodies above the limits before HSP sees them (64 KB JSON, 1 MB for the few addresses with a row for every flat, 5 MB + 256 KB multipart), waits 150 s for the answer and does not forward `/actuator`.
3. **The caller's address.** Caddy is set up without trusted proxies, so it overwrites a forwarded address that the caller sent with the address it sees. The API uses `server.forward-headers-strategy: native` and trusts the header only from the one fixed address of the proxy (`server.tomcat.remoteip.internal-proxies`). `StartupSettingsGuard` refuses `native` without that address or with a wide range. The API port is not published.
4. **The migration is its own step.** `--hsp.command=migrate` runs Flyway with the owner's name and password and ends. On a server the application runs with `hsp.db.migrate-at-start=false`: it migrates nothing, compares the history of the database with its own migrations through its own connection, and refuses to start with one clear line when they differ. The guard refuses an owner password in the environment of a running server. The owner role has no superuser rights. Local, test and dev keep the migration at the start.
5. **Request limits are counted in the database**, in `action_attempt` through `ActionLimiter` (F-025), per person and, where named, per society. They hold with two servers and after a restart. The proxy counts nothing. Places that protect the memory of one server (exports, pictures, the queue of messages) stay per server.
6. **Memory and restart:** `-Xmx` set explicitly, a container limit of heap + 1,200 MB (README "Memory"), `MALLOC_ARENA_MAX=2`, `-XX:+ExitOnOutOfMemoryError`, `restart: unless-stopped`. PostgreSQL runs with `log_error_verbosity = terse`.

## Alternatives
| Option | Why not |
|---|---|
| nginx | Works, but needs a second tool and a timer for certificates, and trusts a forwarded header unless it is told not to |
| Traefik | Its set-up reads the container engine's socket; more rights than this job needs |
| The load balancer or TLS service of a hosting provider | No provider is chosen; the limits per address would depend on how that service passes the address on |
| Next.js as the proxy for the API | Rejected in ADR-006: the API would no longer see the caller |
| Limits in the proxy, per network address | A society behind one office address would share one limit; the criteria ask for limits per person and society |
| Limits in memory, or in Redis | In memory they do not hold with two servers; Redis is one more service, and the counts are small |
| The Flyway command-line tool for the migration | A second copy of the settings and placeholders, and one more image |
| Keep the migration in the start, with an owner without superuser rights | The owner password would still be in the running application (B-030) |

## Consequences
- Web and API need two host names of one site, as ADR-006 says.
- A new version is put on a server in two steps: `migrate`, then the application. An application that is started first refuses to start and changes nothing.
- Every request with a limit costs one short transaction more. The heavy requests are the ones that have a limit.
- **Not proven by this round and never to be counted as run:** a real server, a real domain and a certificate of a public authority. The definition is started for tests only, with its own names and ports (`infra/server/smoke.sh`, CI job `server`), in the profile `dev`, because a strict profile refuses the mail catcher.
- Backup, encryption of the disks, the file store and the mail provider are settings of the operator at the first real server; they are not part of this definition.

## Amended 2026-12-28 (developer, batch 4; for review by the architect and the security tester)
1. **The binding key comes from the operator** (point 4 did not say how the application gets it; ADR-012 D-11 names this way). Only the table owner can read `hsp_rls.binding_key`, and the running application is not the owner any more. So the operator sets `HSP_DB_BINDING_KEY` (at least 32 bytes) for the step and for the application. The step stores its SHA-256 as the owner; the application derives the same and tries it once at the start on its own connection. A wrong key refuses the start. The application role still cannot read the table. To change the key: stop the application, change the value, run the step, start the application.
2. **The history is readable for the application role** (`GRANT SELECT ON flyway_schema_history`, V36). A database before V36 is refused with "older than V36" instead of its number.
3. **`HSP_WEB_STANDALONE=1`** switches the stand-alone output on for the image only: `next start` and the browser tests stay as they were.
4. **A body without its length is refused by the proxy (411).** Otherwise its size is known only after HSP got a part of it. Browsers and the app always send the length.
5. **`internal-proxies` must be exactly one address**, in every profile that uses `native`; `trusted-proxies` must stay empty.
6. **IPv4 only.** With IPv6, Docker Desktop or Docker without root rights the proxy may see an address of Docker instead of the caller's. The README says so.

## Amended 2026-12-28 (developer, gate G-1 rework 1, SEC-G1-1; for the architect to ratify)
Changes point 2 (what the proxy does with a body) and the sentence "The proxy counts nothing" of point 5. The API has 200 request threads. Rule: **nobody keeps one of them waiting without a bound.**
1. **An ordinary body waits at the proxy.** It is passed on when all of it is there (`request_buffers`, at most 64 KB).
2. **The login comes first** for a file, a body above 8 KB and a stored file to download: the proxy asks `GET /api/v1/me` and gives the 401 of the API back. So a caller without a login fills at most 8 KB for each request. Cost: one short request more for each of these.
3. **Uploads and downloads have 40 places each**, all callers together. They are not held at the proxy, because 5 MB each would fill its memory, and the API holds a whole file in its heap. One more waits up to 10 s, then 503. Two more names of the API in the network (`api-files`, `api-downloads`) make Caddy count them apart.
4. **Limits of time:** 15 s of pause and 1 KB a second on average; a file 30 s and 8 KB a second (5 MB in 11 minutes); a piece of 64 KB of a download 30 s. No rate for answers: Caddy counts it from the start of the request, and a slow upload would never get its answer.
5. **Headers at most 16 KB; memory of the proxy 512 MB** (`GOMEMLIMIT` 440 MB).

| Option | Why not |
|---|---|
| A time limit alone | The threads can be filled again after each cut; a limit short enough to help would cut a permitted file |
| Hold files at the proxy too | About 50 of them fill its memory; Caddy does not write them to a disk |
| More threads, or virtual threads, in the API | More threads move the limit only. Virtual threads take away the bound of all other work and change the application |
| A limit for each address at the proxy | Not in Caddy without a plugin and an image of our own; a society behind one address would share it. The README names the firewall |

**Stays possible:** somebody logged in can hold all places for files, so that others can upload or download no file while it lasts; everything else works. Very many connections or addresses can fill the proxy itself, as before; the bar is higher now.

## Ratified 2026-12-28 (architect, after gate G-1; read in `infra/server/Caddyfile`, `compose.yaml`, `DatabaseStart`, `DatabaseSocietyBinder`, `RequestLimitConfig`)
**Both amendments above are ratified.** They are part of the decision now. Gate G-1 round 2 tested them (`05-security-report.md`). What I add or correct:

1. **Batch 4, point 1, `HSP_DB_BINDING_KEY`: ratified.** It is the only way that keeps the owner's password out of the running application. A function that lets the application read the key was the other way; it would give the key to whoever can run a statement as the application, so it is rejected. The key is a secret of the same rank as the password of the database: it lives in the settings of the server only, and it must not be equal to another secret (B-102 adds that check; it is due before the first real server).
2. **Batch 4, points 2 to 6: ratified** as written. IPv4 only is a limit of this definition, so the address that an operator opens for a number (design 5.4) is an IPv4 address.
3. **Rework 1: ratified.** The rule "nobody keeps a request thread of the API waiting without a bound" is the rule of this ADR from now on. The 40 + 40 places, the 15 s, the login before a file, a body above 8 KB or a download, and the 512 MB of the proxy stay as they are. `ProxyDefinitionTest` holds the places at no more than half of the request threads.
4. **Rules that follow for every later change** (they were true in the code, and not written):
   - An address that works without a login takes a body of at most 8 KB. Today these are the three of `PublicApi`; each needs a few hundred bytes.
   - An address that gives out a stored file ends in `/files/{id}` or `/photos/{id}` and is in the list `@download` of the proxy. `ProxyLimitsIT.theProxyKnowsEveryDownload` is red when one is missing.
   - A new address with one row for every flat goes into `hsp.web.json-large-paths` and into `@large`; `ProxyDefinitionTest` keeps the two lists equal.
   - Work that the API does after it has the whole request must end inside the 150 s of the proxy. The scan of a PDF (batch 7: 2 s to connect, 30 s for the answer) fits.
5. **`/actuator` stays unforwarded, with no exception.** BUG-1 is repaired without the proxy: the page "System status" asks an address of its own under `/api/v1` that needs a login (design section 13.2, D-34). Point 2 of the decision does not change.
6. **What stays possible after rework 1 is repaired in the application, not in the proxy (B-107, Medium).** Each person gets a small number of file requests at a time on one server, counted in memory behind the login check and before the body is read (design section 13.5, D-36). No plugin for Caddy and no image of our own. Planned with batch 7, so it is there before the first society uses a server. Until it is built the sentence "somebody logged in can hold all places for files" stays true.
7. **SEC-G1-5 (Low):** the proxy keeps its lists. The API refuses the other spellings of a path, and that is the protection. One test with B-107 holds this (design 13.6).
8. **Not changed:** "two servers behind one proxy", IPv6, a strict profile as a whole server, a real server, a real domain and a certificate of a public authority were not run by anybody.

## Amended 2026-12-28 (architect, after gate G-2 of the P1 fix round): the time of a stop
Design: `docs/phases/P1-core/02-design.md` section 15.3 (B-115, default D-43, not approved). Not built yet when this note was written; **built 2026-12-29** (T-6.10, `docs/phases/P1-core/03-dev-notes.md`, "Repairs after gate G-2").

The API container gets **60 seconds** to stop (`stop_grace_period`, 40 before). An ordinary stop now does two things one after the other: the web server waits for running requests (30 seconds at most, written in `application.yml`), then the sending parts give back what has not started and wait 15 seconds for e-mails that are being sent (ADR-016, point 9). 15 seconds are the reserve. **Rule:** the two waits and 10 seconds fit into `stop_grace_period`; a check is red when they do not, and whoever adds a wait to the stop adds it to this sum. Java stays process 1 of the image, so the stop signal reaches it. Nothing else of the definition changes.

## Amended 2026-12-29 (architect, after gate G-2 closed): a bound for database connections
Design: `docs/phases/P1-core/02-design.md` section 16 (B-120, defaults D-46 to D-48, not approved). **Built 2026-12-29 (batch 7, run 7a)**, with these additions: the filter remembers the sessions the login check refused, and counts them by the address from then on; the settings of notifications and of the reminders have a lock of the society too and are counted under point 3; `NetworkHasher` hashes the address, `KeyedHasher` stays as it is.

The rule of rework 1 was about request threads. It gets a second one: **nobody keeps a database connection waiting without a bound.**
1. **One caller.** One person has 4 ordinary requests at work on one server and 46 that wait their turn in memory, without a connection; the next is refused at once. A caller without a valid login is counted by his network address, with the same figures. Counted in memory, for one server, like the other places of point 5.
2. **Changes point 6 of the ratification:** the places for files (3 uploads, 8 downloads) are counted in front of the login check, by the person of the access token, in the same filter. The login check reads the database, so nothing that protects the connections may stand behind it.
3. **One society.** At most 3 requests of one society wait for a lock of the society; the next is refused at once and has changed nothing.
4. `StartupSettingsGuard` holds the figures of one person together at three quarters of the pool at most.

| Option | Why not |
|---|---|
| A larger pool | Moves the limit only, and two servers share the connections of one database |
| One number for one person, without waiting | Large enough for two tabs and a phone it would be most of the pool; small enough to protect the pool it would refuse normal screens |
| Wait for the lock of the society before the transaction begins | Changes the structure of about ten services, a later endpoint can forget it, and two servers still need the lock of the database |
| A limit for each address at the proxy | As in rework 1; and a family or a committee behind one address would be one caller |

**Stays possible (Low, accepted):** several persons of several societies together, callers without a login from many addresses, and twice the figures with two servers behind one proxy, which nobody has run.
