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
