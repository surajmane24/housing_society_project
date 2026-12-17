# ADR-010: Spreadsheet import and export
**Status:** Accepted · **Date:** 2026-12-12 · **Author:** architect · **Feature:** F-003 (US-11, US-12), reused by F-012 · **Adds a library:** Apache POI `poi-ooxml` (no change to the locked stack in CLAUDE.md)

## Context
F-003 loads wings, flats and residents from an Excel file (up to 2,000 + 5,000 rows, 5 MB, all or nothing, one import per society at a time: Q9) and exports the list (Q10). Spreadsheet formulas must never run, on import or when the exported file is opened (O-S2, BR-15). F-012 will export reports to Excel too.

## Decision
1. **Library: Apache POI `poi-ooxml`, 5.4.0 or later** (newest 5.x at build time), Apache-2.0. It tells a formula cell from a value without evaluating anything, refuses encrypted files, has zip-bomb limits (`ZipSecureFile`) and parses XML with external entities off. CVE-2025-31672 is fixed in 5.4.0. The CI dependency scan (osv-scanner over the Maven SBOM) must stay green. Alternatives (FastExcel, parsing in the browser with SheetJS) were not chosen: fewer guards, or not trustworthy.
2. **One generic component** `com.hsp.common.spreadsheet` (reader, streaming writer, sheet and column specs). A build rule allows `org.apache.poi..` only there and forbids formula evaluation and writing formulas everywhere.
3. **Import never evaluates.** A formula cell is a row error. Text in name, wing and flat fields must start with a letter or digit and contain no Unicode Cc/Cf characters.
4. **Export neutralises.** Every text cell is a string cell; one that starts with `=`, `+`, `-`, `@`, tab or carriage return also gets the "quote prefix" cell style. The value is unchanged, so an exported file imports again.
5. **Stateless preview.** The preview parses and checks the file and stores nothing. The import uploads the same file again with the SHA-256 of the previewed file, checks everything again against the current data, and saves all or nothing in one transaction. A different file is refused.
6. **One import per society:** `pg_try_advisory_xact_lock` on a per-society key; a second request is refused at once. Then the society row lock, like every change of people and links.
7. **Limits** before parsing: file size (also Spring's multipart limit), magic bytes, zip entry and text size, rows per sheet. A hidden sheet with a version marker refuses old templates.

## Consequences
- The import request can take up to about 30 seconds and holds the society lock; other admins' saves wait meanwhile (rare, admin only). A background job with a status page is the upgrade path if it is too slow.
- POI's object model needs memory; the entry size limit bounds it, and the F-003 timing test measures it.
- POI brings `log4j-api` (API only); it is routed to SLF4J by Spring Boot. `log4j-core` must not enter the dependency tree.
