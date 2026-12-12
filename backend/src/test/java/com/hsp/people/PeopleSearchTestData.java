package com.hsp.people;

/**
 * Test data rule for the number search (BUG-8). Without the right to see numbers, a piece of 4 digits or fewer finds every
 * person whose number ends with it. A test that wants "this piece finds nobody" must first make sure that the piece is not
 * the end of the number it created.
 */
final class PeopleSearchTestData {

    private PeopleSearchTestData() {
    }

    /** True when the digits of any piece (spaces, {@code -} and {@code +} removed) are 4 or fewer and are the end of {@code number}. */
    static boolean anyPieceIsTheEndOf(String number, String... pieces) {
        for (String piece : pieces) {
            String digits = piece.replace(" ", "").replace("-", "").replace("+", "");
            if (!digits.isEmpty() && digits.length() <= 4 && number.endsWith(digits)) {
                return true;
            }
        }
        return false;
    }
}
