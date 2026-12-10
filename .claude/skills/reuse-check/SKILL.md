---
name: reuse-check
description: Search the HSP registry and codebase for existing code, components, endpoints, tables or features that can be reused or extended before creating anything new. Use before writing requirements overlaps, designs, or any new class/component/endpoint/table.
---

# Reuse check

Run this BEFORE you create something new. Record the result in your stage document under **Reuse notes / Reuse plan**.

## Steps
1. **Name what you need** in one line each, e.g. "service to charge an amount to a flat", "paginated filterable list screen", "file upload to S3", "send push to a set of residents".
2. **Search the registry**: open `docs/FEATURE_REGISTRY.md` and look for each need (backend, web, mobile, shared, DB sections).
3. **Search the code** (the registry may be behind):
   - `Grep` for domain words: e.g. `Charge`, `Bill`, `Notification`, `Upload`, `Pageable`, `Flat`, `Resident`.
   - `Glob` for likely places: `backend/src/main/java/com/hsp/common/**`, `packages/shared/**`, `web/src/components/**`, `mobile/src/components/**`.
   - Check `backend/src/main/resources/db/migration/` for existing tables before designing new ones.
4. **Decide for each need** and write a table:

| Need | Existing candidate | Decision | Reason |
|---|---|---|---|
| charge a flat | `common.billing.ChargeService` | Extend (add `chargeType=PENALTY`) | same lifecycle |
| complaint photo upload | `common.storage.FileStorageService` | Reuse as-is | — |
| amenity calendar UI | none | Create new generic `BookingCalendar` | will also serve parking slots |

   Decisions: **Reuse as-is**, **Extend** (generalise it — keep old callers working), **Create new (generic)**, **Create new (specific)** — the last one needs a written reason.
5. **Look for genericity**: if two features need nearly the same thing, propose ONE parameterised component instead of two.
6. If you create something reusable later, it MUST be added to `docs/FEATURE_REGISTRY.md` in the same stage.
