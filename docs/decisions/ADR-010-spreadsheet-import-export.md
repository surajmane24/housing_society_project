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

## Remark of 2026-12-26 (F-012 design, architect): Apache POI 6.0.1, and typed cells
**The library is now `poi-ooxml` 6.0.1** (pull request #25, merged after F-009; `poi.version` in `backend/pom.xml`). This ADR and the F-003 security check were written for 5.x (checked on 5.5.1). The decision of point 1 ("5.4.0 or later, newest 5.x") is replaced by "the pinned version in `pom.xml`, checked again at every major version". **Nothing below was run in the design stage.**

**What the developer checks before the first new export (F-012 US-2, task T-4), and writes under this remark with the results:**
| # | Check | How |
|---|---|---|
| 1 | Reader limits: file size, unpacked size (40 parts, 6 MiB a part, 8 MiB in all), text size | the existing `SpreadsheetTest` and flat import tests, unchanged; the names and defaults of `ZipSecureFile` compared with 6.x |
| 2 | A file with a password, an `.xls` renamed to `.xlsx` | existing tests, unchanged |
| 3 | Outside entities in the XML are not read | existing test, unchanged |
| 4 | A formula cell is flagged and never worked out; hidden rows and merged cells | existing tests, unchanged |
| 5 | Writer: a text that starts with `=`, `+`, `-`, `@`, a tab or a carriage return is a text cell with the same value and the quote prefix; no formula cell anywhere in the file | new read-back test (AC-2.2) |
| 6 | The rule "Apache POI only in `com.hsp.common.spreadsheet`", no `log4j-core` in the dependency tree, the dependency scan of CI | `GuardRailRulesTest`, `dependency:tree`, CI |
| 7 | An exported flat file imports again | the F-003 tests and the browser flow, unchanged |
The security tester repeats 1 to 5 with his own files (AC-2.6). If a guard does not hold and cannot be repaired inside the spreadsheet package, no export is built (AC-2.7).

**Results (developer, F-012 T-4, 2026-12-26): checked with `poi-ooxml` 6.0.1. Every guard holds; nothing had to be repaired.**
| # | Result | Evidence |
|---|---|---|
| 1 | ✅ `ZipSecureFile` has the same settings with the same defaults in 5.5.1 and 6.0.1, printed from both libraries: smallest inflate ratio 0.01, entry size 4 GiB, text size 10 MiB, 1,000 files, grace size 100 KiB; `IOUtils` without a limit. HSP's own values (0.01, 6 MiB, 10 MiB) are in force | `SpreadsheetLimitsTest` (6), `SpreadsheetTest` (existing 11), unchanged; new `SpreadsheetTest.theZipLimitsOfTheLibraryAreOurs` |
| 2 | ✅ refused as "encrypted" and "not an xlsx" | `SpreadsheetTest`, `ImportExportTesterIT`, unchanged |
| 3 | ✅ not read | `SpreadsheetTest`, `SpreadsheetHostileXmlSecTest` (4), unchanged |
| 4 | ✅ | `SpreadsheetTest`, `FlatImportIT`, unchanged |
| 5 | ✅ text cell, same value, quote prefix, in every column; no formula cell on any sheet and no formula element in any part of the file | new `SpreadsheetTest.theSixBeginningsAreTextCellsAndNoFormulaIsAnywhereInTheFile` |
| 6 | ✅ `log4j-core` is not in the dependency tree (only `log4j-api` and `log4j-to-slf4j`); the dependency scan of CI found no issue in 167 packages | `GuardRailRulesTest` (39), `dependency:tree`, CI 51912860629 |
| 7 | ✅ | `FlatExportIT`, `FlatImport*IT`, `ImportExportTesterIT`, `SecurityImportExportIT`, and `import.spec.ts` in CI, unchanged |

**Limits that behave differently from 5.x: none found.** Seen in both versions, for whoever reads such a file in a test: the streaming writer makes zip64 entries, which `java.util.zip.ZipInputStream` cannot read as a stream; POI and `commons-compress` can.

**Typed cells (F-012 design D-7).** Point 4 ("every text cell is a string cell") stays as it is. New, for values that are not texts: `Cells.money` (number cell, format `#,##0.00`; refuses more than 2 decimals or an absolute value of 10^13 or more, so no paisa is lost), `Cells.count` (format `0`), `Cells.date` (date cell, format `dd-mmm-yyyy`), `Cells.bold(...)`. A plain `BigDecimal`, `LocalDate` or text is written exactly as before, so the flat export and its re-import do not change. A bold text is still checked for the quote prefix. No formula is written; a total row holds a value HSP added up. The streaming writer now compresses its temporary files. Report files are described once (`ReportDocument`, ADR-018) and written through this component only.

**The limits hold for the whole Java process (F-012 BUG-4, developer, 2026-12-26).** `SpreadsheetReader` sets them in Apache POI when it is first used; from then on every other reading with POI in the same process has them too, and a larger part is cut off, not refused. Writing is not affected. HSP reads with POI only in `SpreadsheetReader`; tests read large exported files with `HarmlessCellsCheck`.

## Remark of 2026-12-31 (F-012.1 design, architect): files HSP did not make, `.csv`, and lines that are kept

**Nothing below was run in the design stage.** Details: `docs/features/F-012.1-bank-statement-payments/02-design.md` section 5.2, and ADR-020.

1. **A second way into the reader.** A bank statement is not HSP's template: it has no marker sheet and its headings stand in any of the first 40 rows. `SpreadsheetReader.readGrid(bytes, GridLimits)` answers the cells of the first visible sheet as texts, with every guard of point 7 and of the remark of 2026-12-26 in the same order, and with sizes of its own that are **smaller** than the ones of the whole process (3 MiB a part, 4 MiB in all, counted by HSP before the library opens the file). `read` for the template is unchanged. A formula or error cell is still only flagged (point 3).
2. **Reading `.csv`.** `DelimitedTextReader` in the same package, written by us, no library (ADR-020). A `.csv` has no formula: every cell is text and nothing is worked out. Point 4 and ADR-018 ("no CSV") are about files HSP writes and do not change.
3. **Point 5 for a statement.** The preview stores nothing, as here. The save reads the same file again with its SHA-256, as here. Different: it does not save all or nothing as final data, it stores the lines of money in as work that stays open for days, and never the file. The reason is in ADR-020.
4. **Point 6 for a statement:** one upload per bank account at a time, with the same kind of lock.

**What the developer checks in F-012.1 T-3 and writes under this remark with the results:** the checks 1 to 4 of the table of 2026-12-26 for `readGrid`, with files made in the tests; the smaller sizes at their borders; the limits of the `.csv` reader (rows, columns, cell, a quote that never closes, a zero byte, each encoding); that a cell beginning with `=`, `+`, `-` or `@` is never worked out and is shown as text.

**Results (developer, F-012.1 T-3, 2027-01-01), `poi-ooxml` as pinned in `backend/pom.xml`. Every guard holds for `readGrid`; every file was made in the tests.**

| # | Result | Evidence |
|---|---|---|
| 1 | ✅ file size, 5,040 rows, 40 columns and 2,000 characters of a cell to the unit; 3 MiB a part and 4 MiB in all to the byte; 60 MiB of zeros in a small zip stops at the count, before the library opens the file | `ReadGridTest.everyLimitAtItsBorder`, `.threeMebibytesAPartAndFourInAll` |
| 2 | ✅ with a password: "encrypted"; the old Office container, a text, half a zip, another zip, an empty file: refused | `ReadGridTest.whatIsNoSpreadsheet` |
| 3 | ✅ an outside entity in the sheet is not read | `ReadGridTest.outsideEntitiesAreNotRead` |
| 4 | ✅ a formula cell is flagged and its value is not taken; a text `=1+1` is that text; hidden and very hidden sheets are not read | `ReadGridTest.cellsAreReadAsTheyStand`, `.theFirstVisibleSheetWithTheHeadings` |
| 5 | ✅ `.csv`: rows, columns, cell and file size at their borders; a quote that never closes, also in a file of 5 MB; a zero byte and other control characters; UTF-8 with and without mark, UTF-16 in both orders, windows-1252; cells beginning with `=`, `+`, `-`, `@` stay text | `DelimitedTextReaderTest` (13) |
| 6 | ✅ the two files of the sample give the same table | `ReadGridTest.bothFilesOfTheSampleGiveTheSameTable` |

Two things that the remark did not say: (a) a **number** of 16 and more digits in an `.xlsx` is an empty cell, because a spreadsheet keeps 15 digits and the rest were already replaced by zeros when the file was saved; a wrong reference could make two payments look like one. (b) An exception of the library is not passed on as the cause, because its text can hold a cell; only the name of its class is kept. The heap of the largest file is measured in T-18.
