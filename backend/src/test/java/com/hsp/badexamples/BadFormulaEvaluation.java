package com.hsp.badexamples;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Workbook;

/** G-F3-4: runs the formula of an uploaded cell, and writes a formula into a file. */
public class BadFormulaEvaluation {

    public void evaluate(Workbook wb, Cell cell) {
        wb.getCreationHelper().createFormulaEvaluator().evaluate(cell);
    }

    public void write(Cell cell) {
        cell.setCellFormula("1+1");
    }
}
