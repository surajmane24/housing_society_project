/**
 * Reading and writing {@code .xlsx} files (ADR-010, F-003 T-29). The only place that may use Apache POI (build rule G-F3-4); nobody
 * evaluates or writes a formula. Reused by the report exports of F-012.
 */
package com.hsp.common.spreadsheet;
