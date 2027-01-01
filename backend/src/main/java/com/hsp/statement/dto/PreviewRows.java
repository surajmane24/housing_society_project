package com.hsp.statement.dto;

import java.util.List;

/** In the order of the request; the row numbers are 1, 2, and so on. */
public record PreviewRows(List<ReadLine> lines) {}
