package com.hsp.billing.dto;

/** F-010 E3 (AC-15.1): flats in the list, flats that will be reminded, the skipped ones by reason, and the number of people. */
public record BulkReminderPreview(int flatsInList, int flatsToRemind, ReminderSkips skipped, int people) {

    public record ReminderSkips(int remindedRecently, int nobodyToNotify) {}
}
