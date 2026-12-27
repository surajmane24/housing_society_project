# ADR-018: Reports and exports: figures from one source, one address per part, one gate for every file
**Status:** Accepted (points 1 to 7 built with F-012 slices 1 to 4; the 15-minute proof is open) · **Date:** 2026-12-26 · **Author:** architect · **Feature:** F-012 · **Design:** `docs/features/F-012-admin-dashboard-reports/02-design.md` (sections 0, 5.5, 5.7, 7)

## Context
F-012 shows the committee the figures of bills, money received, dues, expenses and complaints on one page, in two reports, and as Excel and PDF files. Three things can go wrong in a way that matters:
1. A figure on the dashboard differs from the list it leads to (a second sum that forgets a reversed payment).
2. A person sees a part he may not see: the Treasurer sees no complaints, a Committee member no money, residents nothing. `ExpenseFigures` and `ComplaintFigures` check no permission themselves.
3. A file leaves HSP with names and debts: it can attack whoever opens it (`=1+1`), leave without a trace, or use up the server's memory, which was proven with little room (heap + 1,200 MB, ADR-017).

The build allows exactly one permission per address (`hasAuthority('X')`, ADR-007), and the application role cannot read `audit_log`.

## Decision
1. **A module `com.hsp.report` above the features.** It has no table, entity, repository or query. It asks `BillingFigures` (new, a thin door of the billing module), `ExpenseFigures` and `ComplaintFigures`. No feature module knows it. Two build rules keep it so.
2. **One figure, one source.** Each list service gets a `totals(filter)` method, and its own `list(...)` calls it. The dashboard, the reports and the files call the same method with the filter the list would build. A total row is added up by the server from the rows it sends. Nothing is stored, no job prepares anything.
3. **One address per dashboard part, one permission per address.** `DUES_VIEW` for bills and collections, `EXPENSES_VIEW` for income and expenses, `COMPLAINTS_MANAGE` for complaints. No new permission: an export needs the permission of the list or report it comes from. A second permission may only take a figure out of an answer (ADR-007, amendment of 2026-12-26), and the figure service is not called without it.
4. **One description, two formats.** `ReportDocument` (`com.hsp.common.export`) says what a file holds; `XlsxReportRenderer` and `PdfReportRenderer` write it through `SpreadsheetWriter` and `PdfDocument`. So the Excel file and the PDF cannot differ in content, and Apache POI and PDFBox stay in their two packages.
5. **One gate for every export, `ExportGate`:**
   - one export of a person at a time (in memory on the server; a database lock for several servers);
   - 30 files of a person in an hour, counted in the technical table `export_attempt` shared by all servers (files made, not tries);
   - at most 2 exports at the same moment on one server, 10 seconds of waiting, then a clear refusal (429, never a 5xx);
   - one transaction with one snapshot (REPEATABLE READ) for all reads of a file, with the count row and the audit row in it;
   - one audit row `EXPORT` per file with codes only (no name, amount, flat label or search text), one log line with the same rule;
   - the file is built completely in memory and then sent; it is never stored.
6. **Limits:** payments 366 days and 50,000 rows; expenses one financial year and 20,000 rows; PDF 2,000 rows; reports within 60 months. Rows are read in chunks of 1,000 and written with a window of 100 rows. Budget: 64 MB of heap per export.
7. **Formats:** `.xlsx` and `.pdf`. No CSV. Exports are GET requests with the filters of their list, as the flat export of F-003.

## Alternatives
| Option | Why not |
|---|---|
| One address `/dashboard` that answers by person | Needs "any of these permissions", which the build forbids; one forgotten check hands the Treasurer the complaints. A failed part would fail the page |
| New permissions `DASHBOARD_*`, `*_EXPORT` | Would be given to exactly the roles that hold the list permissions: a copy to keep equal. B-006 (configurable permissions) can split them later |
| Grouped SQL sums of the report's own (per month, per kind) | Faster, and exactly the second sum the product owner forbade (entry condition 4) |
| A table of stored figures or a nightly job | Stale figures; a past month can still change (BR-4) |
| Counting the hourly limit from `audit_log` | The application role may only insert there; a read grant would weaken the audit log |
| Changing `UploadTries` and `UploadTurns` into generic classes | Changes the upload path that the 120-minute memory run proved; the shared part is two SQL statements |
| Streaming the file to the client | A failure in the middle would leave half a file and an audit row for a file that never arrived whole |
| A background job with a status page for large files | Not needed at 50,000 rows; it is the upgrade path if a file ever takes more than a minute |

## Consequences
- A request for the year report runs about 30 small indexed sums instead of 3 grouped ones. Accepted for "the same number as the list"; the 3-second target is tested with the data of N-1.
- An export holds a database connection and a place on the server for its whole time (at most 2 per server).
- A dashboard part can hold figures taken a few milliseconds apart; a file cannot.
- The rule "one permission per address" now has a second documented use (narrowing). The API description shows one permission for E1, E2 and E4 although two figures need a second one; the design (7.2) and the tests tell the rest.
- A new technical table with row-level security (`export_attempt`, V28) and one owner function for its purge (ADR-012).

## To be proven by the developer (none of this was tried in the design stage)
1. REPEATABLE READ together with the society binding of ADR-012 (first step of the export task). **Proven 2026-12-26 (T-18):** `ExportGateIT.aFileSeesOneMomentAndOnlyItsSociety`: the society is bound, a row committed after the first read is seen neither through JPA nor by direct SQL, and the next transaction of the pool is READ COMMITTED again.
2. The memory estimates and the times of each file (measured, written into the dev notes and the README). **Done for the reports and the dues list 2026-12-26 (T-20):** README "Exports"; one of the largest alone was made with a heap of 20 to 24 MB, two at once with 32 MB (two PDFs in Devanagari at once were not tried with so little), below the budget of 64 MB each. **Payments and expenses 2026-12-26 (T-22, T-23):** 50,000 payments 4.2 MB, 16 s, heap 20 MB, two at once 32 MB; 20,000 expenses 1.4 MB, 3 s, heap 16 MB. R-6 (slow offset reads at the end) did not happen; no keyset read is needed. PDFBox worked out the joining of Devanagari letters for every text, also for amounts: 2,000 rows took 20.8 s. A report now draws text without Devanagari with a plain font object (same glyphs, `PdfPageSetupTest`): 0.5 s.
3. Fifteen minutes of the largest exports beside the upload load of the load tool, marks P1 to P3 (F-012 AC-11.10). No mark and not the memory figure is changed to pass. **Done 2026-12-26 (T-26):** 148 files, two at a time, no 500, not stopped, highest 1,391.1 MB of 1,712 (81.3 %; mark 1,540.8 MB). The exports take processor time from the uploads: about half as many pictures a minute, and good pictures of 50 megapixels were mostly refused, most likely by their time limit of 6 seconds.

## Amended 2026-12-28 (Phase 1 fix round, architect): one place for a society, files of other kinds, the time limit
Design: `docs/phases/P1-core/02-design.md` (sections 5.2, 5.7).
- One society holds at most one export place of a server (B-004); a second file of the same society waits for the place and is then told to try again.
- `ExportGate.guard` holds the checks of the gate without the rendering, for a file that is not a `ReportDocument`; the flat export goes through it (B-085).
- A file that passes the time limit is answered with its own code `EXPORT_TOOK_TOO_LONG` and counts in "30 an hour" (B-083).
