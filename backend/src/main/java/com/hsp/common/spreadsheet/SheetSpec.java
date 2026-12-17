package com.hsp.common.spreadsheet;

import java.util.List;

/** What a sheet of a template looks like: its name, the headers of row 1 (compared trimmed and ignoring case) and the most data rows allowed. */
public record SheetSpec(String name, List<String> headers, int maxRows) {}
