package com.hsp.common.export;

import java.util.Map;

/**
 * The fixed texts of the exported files, in English whatever the language of the person (F-012 AC-8.9, Q9). They are the English texts of the screens; a test
 * compares them with {@code en.json}, so that a file and its screen use the same words.
 */
public final class ReportTexts {

    public static final String TOTAL = "Total";
    public static final String CATEGORY = "Category";
    public static final String AMOUNT = "Amount";
    public static final String NO_ROWS = "No rows match";

    // ---- dues (AC-4.7, 4.8, 6.1, 6.4)
    public static final String DUES = "Dues list";
    public static final String OVERDUE_DUES = "Overdue dues (defaulters list)";
    public static final String ADVANCES = "Flats with an advance";
    public static final String OVERDUE_NOTE =
            "HSP lists flats with dues past the due date. Whether a member is a defaulter under your bye-laws is for the committee to decide.";
    public static final String DUES_NOTE = "Total dues is what all flats owe today, from every month and from before HSP. It is not Billed minus Received of one month.";
    public static final String TOTAL_DUES = "Total dues";
    public static final String ADVANCES_HELD = "Advances held";

    // ---- collections and expenses (AC-4.9, 5.3, 5.5, 5.6)
    public static final String COLLECTIONS = "Collections and expenses";
    public static final String MONTH = "Month";
    public static final String BILLED = "Billed";
    public static final String RECEIVED = "Received";
    public static final String SPENT = "Spent";
    public static final String RECEIVED_MINUS_SPENT = "Received minus spent";
    public static final String INCOME_NOTE = "Income that is not recorded in HSP (for example bank interest) is not included.";
    public static final String NONE_SPENT = "No expenses are counted in this period.";

    // ---- payments and expenses (AC-10.1 to 10.3)
    public static final String PAYMENTS = "Payments";
    public static final String EXPENSES = "Expenses";
    public static final String STATUS = "Status";
    public static final String MODE = "Mode";

    // ---- complaint statistics (AC-7.1 to 7.4)
    public static final String STATISTICS = "Complaint statistics";
    public static final String RAISED = "Raised in the period";
    public static final String NOT_CLOSED = "Of these not closed today";
    public static final String CLOSED = "Closed in the period";
    public static final String NO_RATINGS = "No ratings in this period";

    private static final Map<String, String> BANDS = Map.of("D1_30", "1 to 30 days", "D31_60", "31 to 60 days", "D61_90", "61 to 90 days", "OVER_90", "Over 90 days");

    /** How somebody paid the society, or the society a vendor. */
    private static final Map<String, String> PAYMENT_MODES = Map.of("CASH", "Cash", "CHEQUE", "Cheque", "UPI", "UPI", "BANK_TRANSFER", "Bank transfer");

    private static final Map<String, String> PAYMENT_STATUSES = Map.of("RECORDED", "Recorded", "REVERSED", "Reversed");

    private static final Map<String, String> REVERSAL_KINDS = Map.of("PAYMENT_FAILED", "Payment failed", "ENTERED_BY_MISTAKE", "Entered by mistake");

    private static final Map<String, String> EXPENSE_STATUSES =
            Map.of("RECORDED", "Recorded", "WAITING_APPROVAL", "Waiting for approval", "APPROVED", "Approved", "REJECTED", "Rejected", "CANCELLED", "Cancelled");

    private static final Map<String, String> EXPENSE_CATEGORIES = Map.ofEntries(
            Map.entry("ELECTRICITY", "Electricity"),
            Map.entry("WATER", "Water"),
            Map.entry("SECURITY", "Security"),
            Map.entry("HOUSEKEEPING", "Housekeeping and cleaning"),
            Map.entry("REPAIRS_MAINTENANCE", "Repairs and maintenance"),
            Map.entry("LIFT", "Lift"),
            Map.entry("STAFF_SALARIES", "Staff salaries"),
            Map.entry("GARDEN_PEST_CONTROL", "Garden and pest control"),
            Map.entry("INSURANCE", "Insurance"),
            Map.entry("TAXES_STATUTORY", "Taxes and statutory fees"),
            Map.entry("AUDIT_LEGAL_PROFESSIONAL", "Audit, legal and professional fees"),
            Map.entry("EVENTS_FESTIVALS", "Events and festivals"),
            Map.entry("OFFICE_BANK_CHARGES", "Office and bank charges"),
            Map.entry("OTHER", "Other"));

    private static final Map<String, String> COMPLAINT_CATEGORIES = Map.ofEntries(
            Map.entry("WATER_PLUMBING", "Water supply and plumbing"),
            Map.entry("ELECTRICITY", "Electricity"),
            Map.entry("LIFT", "Lift"),
            Map.entry("SECURITY_SAFETY", "Security and safety"),
            Map.entry("CLEANING_GARBAGE", "Cleaning and garbage"),
            Map.entry("PARKING", "Parking"),
            Map.entry("COMMON_AMENITIES", "Garden, clubhouse and common amenities"),
            Map.entry("NOISE_NUISANCE", "Noise and nuisance"),
            Map.entry("PEST_CONTROL", "Pest control"),
            Map.entry("BUILDING_REPAIRS", "Building repairs and leakage"),
            Map.entry("OTHER", "Other"));

    private ReportTexts() {}

    /** The days overdue of a band of the dues list. */
    public static String band(Enum<?> band) {
        return of(BANDS, band);
    }

    public static String paymentMode(Enum<?> mode) {
        return of(PAYMENT_MODES, mode);
    }

    public static String paymentStatus(Enum<?> status) {
        return of(PAYMENT_STATUSES, status);
    }

    public static String reversalKind(Enum<?> kind) {
        return of(REVERSAL_KINDS, kind);
    }

    public static String expenseStatus(Enum<?> status) {
        return of(EXPENSE_STATUSES, status);
    }

    public static String expenseCategory(Enum<?> category) {
        return of(EXPENSE_CATEGORIES, category);
    }

    public static String complaintCategory(Enum<?> category) {
        return of(COMPLAINT_CATEGORIES, category);
    }

    private static String of(Map<String, String> texts, Enum<?> value) {
        String text = texts.get(value.name());
        if (text == null) {
            throw new IllegalStateException("No text for " + value.name());
        }
        return text;
    }
}
