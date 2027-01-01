package com.hsp.common.spreadsheet;

/**
 * How large a table of somebody else may be (F-012.1 design 5.2). One more refuses the file; nothing is cut. Smaller than the limits of Apache POI, which hold for the
 * whole process.
 *
 * @param maxRows the last row of the file that may hold something
 * @param maxColumns the last column that may hold something
 * @param maxPartBytes real unpacked size of one part of an {@code .xlsx}, {@code maxTotalBytes} of all parts; counted before the library opens the file
 */
public record GridLimits(int maxFileBytes, int maxRows, int maxColumns, int maxCellChars, int maxPartBytes, int maxTotalBytes) {}
