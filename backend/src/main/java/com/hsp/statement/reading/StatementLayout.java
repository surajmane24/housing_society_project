package com.hsp.statement.reading;

import com.hsp.statement.reading.StatementWords.Field;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where things stand in a statement (design 4.2).
 *
 * @param headingRow the row of the headings as a person counts, from 1
 */
public record StatementLayout(@NotNull(message = "{validation.required}") @Min(value = 1, message = "{validation.min}") @Max(value = 40, message = "{validation.max}") Integer headingRow,
        @NotNull(message = "{validation.required}") @Valid Columns columns, @NotNull(message = "{validation.required}") AmountForm amountForm) {

    public enum AmountForm {
        /** Money in and money out each have a column. */
        TWO_COLUMNS,
        /** One amount column and one that says Dr or Cr. */
        ONE_COLUMN_DRCR_COLUMN,
        /** One amount column with Dr or Cr behind the amount. */
        ONE_COLUMN_CR_SUFFIX
    }

    /** Column numbers from 0; null: the statement has no such column. */
    public record Columns(@Min(value = 0, message = "{validation.min}") Integer date, @Min(value = 0, message = "{validation.min}") Integer text,
            @Min(value = 0, message = "{validation.min}") Integer moneyIn, @Min(value = 0, message = "{validation.min}") Integer moneyOut,
            @Min(value = 0, message = "{validation.min}") Integer reference, @Min(value = 0, message = "{validation.min}") Integer balance,
            @Min(value = 0, message = "{validation.min}") Integer amount, @Min(value = 0, message = "{validation.min}") Integer drCr) {

        static Columns of(Map<Field, Integer> m) {
            return new Columns(m.get(Field.date), m.get(Field.text), m.get(Field.moneyIn), m.get(Field.moneyOut), m.get(Field.reference), m.get(Field.balance), m.get(Field.amount),
                    m.get(Field.drCr));
        }

        /** The columns that are set. */
        Map<Field, Integer> chosen() {
            Map<Field, Integer> m = new EnumMap<>(Field.class);
            Integer[] all = {date, text, moneyIn, moneyOut, reference, balance, amount, drCr};
            for (Field f : Field.values()) {
                if (all[f.ordinal()] != null) {
                    m.put(f, all[f.ordinal()]);
                }
            }
            return m;
        }
    }

    /** What is wrong with a layout that a person sent: the field, and a message key. */
    public record Problem(String field, String messageKey) {}

    /** Date, text and money in are required (AC-2.3); no column twice; every column inside the table. */
    public List<Problem> problems(int maxColumns) {
        Map<Field, Integer> chosen = columns.chosen();
        List<Field> needed = new ArrayList<>(List.of(Field.date, Field.text));
        switch (amountForm) {
            case TWO_COLUMNS -> needed.add(Field.moneyIn);
            case ONE_COLUMN_DRCR_COLUMN -> needed.addAll(List.of(Field.amount, Field.drCr));
            case ONE_COLUMN_CR_SUFFIX -> needed.add(Field.amount);
        }
        List<Problem> out = new ArrayList<>();
        for (Field f : needed) {
            if (!chosen.containsKey(f)) {
                out.add(new Problem("columns." + f, "validation.required"));
            }
        }
        Set<Integer> used = new HashSet<>();
        chosen.forEach((field, column) -> {
            if (column < 0 || column >= maxColumns) {
                out.add(new Problem("columns." + field, "validation.column"));
            } else if (!used.add(column)) {
                out.add(new Problem("columns." + field, "validation.columnTwice"));
            }
        });
        return out;
    }
}
