package com.hsp.badexamples;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** G-F3-4: a feature that opens a workbook itself, past the guards of the spreadsheet component. */
public class BadPoiOutsideSpreadsheet {

    public int sheets() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            return wb.getNumberOfSheets();
        }
    }
}
