# ADR-014: PDF documents: Apache PDFBox with an embedded font, behind one component
**Status:** Accepted · **Date:** 2026-12-20 · **Author:** architect · **Feature:** F-005 · **Design:** `docs/features/F-005-payments-dues/02-design.md` (D-5, section 5.7)

## Context
F-005 needs a receipt and a bill as A4 PDF, F-012 will need reports. The text comes from users (payer, remark, society name). It must appear exactly as typed and must never be read as markup or make the server call an address (AC-13.4, F-004/OBS-1). Names in Devanagari and the sign ₹ must be readable (AC-13.5).

## Decision
1. **Apache PDFBox 3.0.8** (Apache License 2.0), dependency `org.apache.pdfbox:pdfbox`, with `org.bouncycastle` excluded (only needed for encryption and signatures, which HSP does not use).
2. **Font Mukta**, Regular and Bold (SIL Open Font License 1.1), as `.ttf` in `backend/src/main/resources/fonts/` with its `OFL.txt`. It covers Latin, Devanagari and ₹ and is embedded as a subset.
3. **One component, `com.hsp.common.pdf`.** Features describe a document (heading, label and value rows, table, note, mark "CANCELLED"); only this package knows PDFBox. ArchUnit rule `PDFBOX_ONLY_IN_THE_PDF_COMPONENT`, like the one for Apache POI (ADR-010).
4. PDFs are made on request from stored data and never stored.
5. **Phone:** the new Expo modules `expo-file-system` and `expo-sharing` (SDK 58 versions, installed with `npx expo install`) write the PDF to the cache folder and open the share sheet.

## Checked before the decision (throw-away test, 2026-12-20)
- `<b>A & B</b> <img src="http://example.com/x"> &lt;` and `₹1,05,000.50` came out character by character.
- Devanagari with conjuncts and the short i was readable on the rendered page, no empty boxes. Small flaw: the reph in "मर्यादित" sits slightly off.
- First document 0.4 s, later ones 50 to 70 ms; file about 17 KB.
- **A character without a glyph (emoji, Tamil, Gujarati, Chinese) throws `IllegalArgumentException`.** The component must replace it with "?" before measuring and drawing.
- Text extraction of Devanagari is lossy. Tests check glyphs and a rendered page, not extracted Devanagari text.

## Alternatives
| Option | Why not |
|---|---|
| HTML to PDF (openhtmltopdf) | User text would pass through an HTML engine; one missed escape gives markup or an outside request |
| OpenPDF | LGPL/MPL; no advantage for two simple layouts |
| iText | AGPL or a paid licence |
| Headless browser | Heavy, and the same risk as HTML |
| PDF made on the client | Two implementations; the receipt would not come from the stored copies |

## Consequences
- No HTML, so layout is written in Java: wrapping and page breaks are the component's job.
- Characters outside Latin and Devanagari are shown as "?" (R-3 of the design). Another script needs another font.
- `osv-scanner` in CI covers the new dependency.

## Amended 2026-12-26 (F-012 design, architect): page set-up for reports
`PdfDocument.create(PageSetup)` with `PageSetup(title, landscape, headerLines)`: A4 portrait or landscape, and up to four header lines drawn on every page (society name, report name, period, "Made on … by …") beside "Page x of y". `create(title, pageMark)` stays and gives the pages of the receipt and the bill unchanged. A table can draw its last rows bold (total rows). The page geometry moves from constants to fields of the document. Header lines are cleaned like every text; the rules `PDFBOX_ONLY_IN_THE_PDF_COMPONENT` and `NO_PDF_LINKS_ACTIONS_OR_FORMS` are unchanged. Report PDFs are written by `PdfReportRenderer` (`com.hsp.common.export`, ADR-018) through this component only. A PDF of a list has at most 2,000 rows (about 60 landscape pages); it is built in memory like the receipt. A PDF that holds names ends with the line about scripts other than Latin and Devanagari (F-012 AC-9.6). **To check before the first report PDF:** whether Mukta has a glyph for the minus sign U+2212; if not, a negative amount is drawn with a hyphen-minus, never with "?". **Checked (F-012 T-17, 2026-12-26): it has one.** A report loads each font a second time without the joining of letters and draws every text without Devanagari with it: the same glyphs, about 40 times faster for a list; the receipt and the bill are drawn exactly as before (`PdfPageSetupTest`).
