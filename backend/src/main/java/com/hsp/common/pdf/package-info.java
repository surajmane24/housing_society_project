/**
 * Making PDF documents (ADR-014, F-005 T-15). The only place that may use Apache PDFBox (build rule PDFBOX_ONLY_IN_THE_PDF_COMPONENT);
 * no link, no action and no form is ever written (build rule NO_PDF_LINKS_ACTIONS_OR_FORMS). Reused by the reports of F-012.
 */
package com.hsp.common.pdf;
