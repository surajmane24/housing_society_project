package com.hsp.common.error;

import org.springframework.http.HttpStatus;

/** Stable, machine-readable error codes (AC-5.1). Clients switch on {@code code}, never on the text. */
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    BAD_REQUEST(HttpStatus.BAD_REQUEST),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    CONFLICT(HttpStatus.CONFLICT),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT),
    /** Login code: wrong code; the answer says how many tries are left. */
    OTP_INCORRECT(HttpStatus.BAD_REQUEST),
    /** Login code: expired, used, replaced, no tries left or never requested. All look the same from outside. */
    OTP_NOT_VALID(HttpStatus.BAD_REQUEST),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    /** Too many wrong login codes from one network address: every code and every code request from it is refused. */
    TOO_MANY_WRONG_CODES(HttpStatus.TOO_MANY_REQUESTS),
    MOBILE_IN_USE(HttpStatus.CONFLICT),
    MOBILE_NOT_AVAILABLE(HttpStatus.CONFLICT),
    OWN_ACCESS(HttpStatus.CONFLICT),
    LAST_ADMIN(HttpStatus.CONFLICT),
    INVALID_STATE(HttpStatus.CONFLICT),
    /** F-003: a unique value (wing code, flat number) is already taken; the field error names the field. */
    DUPLICATE_VALUE(HttpStatus.CONFLICT),
    WING_HAS_FLATS(HttpStatus.CONFLICT),
    FLAT_HAS_HISTORY(HttpStatus.CONFLICT),
    /** F-003: the person already has a current link to this flat (BR-5). */
    ALREADY_LINKED(HttpStatus.CONFLICT),
    /** F-003: the flat already has a current tenancy (BR-4). */
    TENANCY_EXISTS(HttpStatus.CONFLICT),
    /** F-003: the primary person of a household cannot leave while others of the same relation stay; make another primary first. */
    PRIMARY_MUST_CHANGE(HttpStatus.CONFLICT),
    /** F-003: a household has the most family members the settings allow (BR-12). */
    FAMILY_LIMIT(HttpStatus.CONFLICT),
    /** F-003: the chosen person is deactivated; the admin must confirm that he gets access back. */
    REACTIVATION_NEEDED(HttpStatus.CONFLICT),
    /** F-003: the import file cannot be read as a template; the property {@code reason} says why (E-11). */
    IMPORT_FILE_INVALID(HttpStatus.BAD_REQUEST),
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE),
    /** B-004: a request without a file is larger than allowed; it was not read. */
    REQUEST_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE),
    /** F-003: another import of this society is running (AC-11.9). */
    IMPORT_RUNNING(HttpStatus.CONFLICT),
    /** F-003: the file is not the one that was previewed. */
    IMPORT_FILE_CHANGED(HttpStatus.CONFLICT),
    /** F-003: the file has errors (again, against the data as it is now); the property {@code preview} has them. */
    IMPORT_HAS_ERRORS(HttpStatus.UNPROCESSABLE_CONTENT),
    /** F-004: the billing lock of the society is held (a run, a cancel or a set-up change). */
    BILLING_BUSY(HttpStatus.CONFLICT),
    /** F-004: automatic billing, preview or generate without a first billing month or an active head; property {@code missing}. */
    BILLING_NOT_READY(HttpStatus.CONFLICT),
    /** F-004: the month is outside the allowed window (BR-14); properties {@code earliest} and {@code latest}. */
    BILL_MONTH_NOT_ALLOWED(HttpStatus.BAD_REQUEST),
    FIRST_MONTH_LOCKED(HttpStatus.CONFLICT),
    /** F-004: a rate for a month that already has bills; properties {@code billedUpTo} and {@code firstOpenMonth}. */
    RATE_MONTH_HAS_BILLS(HttpStatus.CONFLICT),
    LAST_RATE(HttpStatus.CONFLICT),
    CHARGE_HEAD_IN_USE(HttpStatus.CONFLICT),
    CHARGE_METHOD_LOCKED(HttpStatus.CONFLICT),
    ACTIVE_HEAD_LIMIT(HttpStatus.CONFLICT),
    BILL_ALREADY_CANCELLED(HttpStatus.CONFLICT),
    /** Reserved for F-005: a {@code BillCancellationPolicy} refuses the cancel because the bill has a payment. */
    BILL_HAS_PAYMENT(HttpStatus.CONFLICT),
    /** F-005: the same reference is on a live payment of the same mode; properties receiptNumber, flatLabel, paymentId. */
    PAYMENT_REFERENCE_USED(HttpStatus.CONFLICT),
    /** F-005: the same form key came again with other content or from another person. */
    PAYMENT_ALREADY_SAVED(HttpStatus.CONFLICT),
    PAYMENT_ALREADY_REVERSED(HttpStatus.CONFLICT),
    RECEIPT_NUMBER_LIMIT(HttpStatus.CONFLICT),
    /** F-012.1: another bank account of the society has this short name, ignoring capitals; the field error is on {@code name}. */
    BANK_ACCOUNT_NAME_USED(HttpStatus.CONFLICT),
    /** F-012.1: property {@code most}. */
    BANK_ACCOUNT_LIMIT(HttpStatus.CONFLICT),
    /** F-012.1: it can only be switched off (AC-1.3). */
    BANK_ACCOUNT_HAS_STATEMENTS(HttpStatus.CONFLICT),
    /** F-012.1: property {@code reason} ({@code StatementFiles.Refusal}); the text says what to do. */
    STATEMENT_FILE_REFUSED(HttpStatus.BAD_REQUEST),
    /** F-012.1: statements are uploaded only to an account that is switched on (AC-1.3). */
    BANK_ACCOUNT_INACTIVE(HttpStatus.CONFLICT),
    /** F-012.1: this server is reading as many statement files as it may (D-13); property {@code retryAfterSeconds}. 429 and not 503: nothing is broken. */
    STATEMENT_READER_BUSY(HttpStatus.TOO_MANY_REQUESTS),
    /** F-012.1: the file to save is not the one that was looked at (D-3). */
    STATEMENT_FILE_CHANGED(HttpStatus.CONFLICT),
    /** F-012.1: field errors on {@code layout.*}. */
    STATEMENT_LAYOUT_INVALID(HttpStatus.BAD_REQUEST),
    /** F-012.1: the file names another account number; it is saved only after a confirmation (AC-2.7). */
    STATEMENT_ACCOUNT_DIGITS(HttpStatus.CONFLICT),
    /** F-012.1: a statement of this bank account is being saved; nobody waits for the lock (D-4). */
    STATEMENT_UPLOAD_BUSY(HttpStatus.CONFLICT),
    /** F-012.1: money was recorded from it (AC-10.3). */
    STATEMENT_HAS_RECORDED_LINES(HttpStatus.CONFLICT),
    /** F-012.1: properties {@code open} and {@code sum} (AC-6.3). */
    LINE_PARTS_SUM(HttpStatus.BAD_REQUEST),
    /** F-012.1: recorded, already recorded, set aside or with a date that is not allowed. */
    LINE_NOT_OPEN(HttpStatus.CONFLICT),
    /** F-012.1: property {@code summary} with the figures of now (AC-7.2). */
    STATEMENT_SELECTION_CHANGED(HttpStatus.CONFLICT),
    NOTHING_TO_RECORD(HttpStatus.CONFLICT),
    /** F-012.1: a typed reference that another line of the bank account has (AC-6.4). */
    LINE_REFERENCE_ON_OTHER_LINE(HttpStatus.CONFLICT),
    NO_LATE_FEE(HttpStatus.CONFLICT),
    LATE_FEE_ALREADY_WAIVED(HttpStatus.CONFLICT),
    /** F-005: a flat with a bill, payment or opening balance cannot be deleted. */
    FLAT_HAS_BILLING_HISTORY(HttpStatus.CONFLICT),
    /** F-005: a PDF could not be made. */
    DOCUMENT_FAILED(HttpStatus.INTERNAL_SERVER_ERROR),
    /** F-004: a manual bill run stopped, nothing was saved; properties {@code runId}, {@code failureCode}, {@code flatLabel}. */
    BILL_RUN_FAILED(HttpStatus.UNPROCESSABLE_CONTENT),
    /** F-006: the flats or amounts are no longer those of the preview the person confirmed (AC-2.6). */
    CHARGE_PREVIEW_STALE(HttpStatus.CONFLICT),
    /** F-006: the same form key came again with other content or from another person; property {@code chargeId}. */
    CHARGE_ALREADY_ISSUED(HttpStatus.CONFLICT),
    /** F-006: the amount of a flat is below 0.01 or above 99,99,999.99; properties {@code flatLabel}, {@code amount}. */
    CHARGE_AMOUNT_OUT_OF_RANGE(HttpStatus.UNPROCESSABLE_CONTENT),
    /** F-006: a one-time charge stopped, nothing was saved; property {@code failureCode}. */
    CHARGE_ISSUE_FAILED(HttpStatus.UNPROCESSABLE_CONTENT),
    /** F-006: the charge has no live bill left. */
    CHARGE_ALREADY_CANCELLED(HttpStatus.CONFLICT),
    /** F-007: the content of an uploaded file is not accepted; property {@code reason} ({@code EMPTY}, {@code TYPE}, {@code UNREADABLE}, {@code TOO_MANY_PIXELS},
     * {@code VIRUS}). */
    FILE_REFUSED(HttpStatus.UNPROCESSABLE_CONTENT),
    /** F-007: no such file for this caller and this record; one answer for every reason. */
    FILE_NOT_FOUND(HttpStatus.NOT_FOUND),
    /** F-007: too many uploaded files that no record uses yet; property {@code max}. */
    FILE_LIMIT_REACHED(HttpStatus.CONFLICT),
    /** F-007: the file storage does not answer, or the stored bytes are not the ones that were saved. */
    FILE_STORAGE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    /** B-065: the virus check cannot be asked, so no PDF is accepted; pictures are. */
    FILE_SCAN_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    /** F-007: the same form key came again with other content or from another person; property {@code expenseId}. */
    EXPENSE_ALREADY_SAVED(HttpStatus.CONFLICT),
    /** F-007: an approved expense is never changed, only cancelled (BR-5). */
    EXPENSE_APPROVED_LOCKED(HttpStatus.CONFLICT),
    /** F-007: a cancelled expense is final. */
    EXPENSE_CANCELLED(HttpStatus.CONFLICT),
    /** F-007: while an expense waits or is rejected, only its Sender changes it; property {@code senderName}. */
    EXPENSE_SENDER_ONLY(HttpStatus.CONFLICT),
    /** F-007: the expense date is more than 365 days ago (AC-4.9). */
    EXPENSE_TOO_OLD(HttpStatus.CONFLICT),
    /** F-007: there is nothing to approve or reject; property {@code status}. */
    EXPENSE_NOT_WAITING(HttpStatus.CONFLICT),
    /** F-007: nobody approves or rejects what he sent (BR-4). */
    EXPENSE_OWN_APPROVAL(HttpStatus.CONFLICT),
    /** F-007: the approval cannot be switched on with fewer than two Active Admins or Treasurers. */
    APPROVAL_NEEDS_TWO(HttpStatus.CONFLICT),
    /** F-008 (AC-10.3, 10.4): the person has no current flat link and no committee role; one answer on every notice address. */
    NOTICES_NOT_LINKED(HttpStatus.FORBIDDEN),
    NOTICE_ALREADY_PUBLISHED(HttpStatus.CONFLICT),
    /** F-008: the same form key came again with other content or from another person; property {@code noticeId}. */
    NOTICE_ALREADY_SAVED(HttpStatus.CONFLICT),
    /** F-008: a withdrawn notice is final. */
    NOTICE_WITHDRAWN(HttpStatus.CONFLICT),
    /** F-008: only a draft can be deleted. */
    NOTICE_NOT_DRAFT(HttpStatus.CONFLICT),
    /** F-008: a draft cannot be withdrawn and has no read receipts. */
    NOTICE_NOT_PUBLISHED(HttpStatus.CONFLICT),
    /** F-008: only a notice that residents can see can be pinned. */
    NOTICE_NOT_LIVE(HttpStatus.CONFLICT),
    NOTICE_PIN_LIMIT(HttpStatus.CONFLICT),
    /** F-008: 3 Urgent notices in the last 24 hours; property {@code retryAt}. */
    NOTICE_URGENT_LIMIT(HttpStatus.CONFLICT),
    /** B-067: so many normal notices of the society in the last 24 hours; properties {@code most} and {@code retryAt}. */
    NOTICE_LIMIT(HttpStatus.CONFLICT),
    /** F-009 (AC-2.8): the person has no current flat link; one answer on every resident address of complaints, before any id is looked at. */
    COMPLAINTS_NOT_LINKED(HttpStatus.FORBIDDEN),
    /** F-009: the same form key came again with other content or from another person. */
    COMPLAINT_ALREADY_SAVED(HttpStatus.CONFLICT),
    /** F-009: somebody else changed the complaint after the caller opened it (AC-8.7). */
    COMPLAINT_CHANGED(HttpStatus.CONFLICT),
    /** F-009: property {@code complaintStatus} ({@code status} is the HTTP status of every problem). */
    COMPLAINT_STEP_NOT_POSSIBLE(HttpStatus.CONFLICT),
    COMPLAINT_CLOSED(HttpStatus.CONFLICT),
    /** F-009: 5 complaints in the last 24 hours; property {@code nextAt}. */
    COMPLAINT_DAILY_LIMIT(HttpStatus.TOO_MANY_REQUESTS),
    /** F-009: 10 complaints of the person are not closed. */
    COMPLAINT_OPEN_LIMIT(HttpStatus.CONFLICT),
    /** F-009: the raiser reopened it twice already (AC-9.3). */
    COMPLAINT_REOPEN_LIMIT(HttpStatus.CONFLICT),
    /** F-009: 20 comments and notes of the person in the last hour; property {@code retryAfterSeconds}. */
    COMPLAINT_COMMENT_RATE(HttpStatus.TOO_MANY_REQUESTS),
    /** B-076: so many steps of handlers on the complaint in the last hour that sent a message; property {@code retryAfterSeconds}. */
    COMPLAINT_UPDATE_RATE(HttpStatus.TOO_MANY_REQUESTS),
    /** F-009: 100 comments and notes on the complaint. */
    COMPLAINT_COMMENT_LIMIT(HttpStatus.CONFLICT),
    /** F-009: 15 photos on the complaint. */
    COMPLAINT_PHOTO_LIMIT(HttpStatus.CONFLICT),
    COMPLAINT_ALREADY_RATED(HttpStatus.CONFLICT),
    COMPLAINT_RATING_NOT_POSSIBLE(HttpStatus.CONFLICT),
    COMPLAINT_ALREADY_REMOVED(HttpStatus.CONFLICT),
    /** F-010: the person has no e-mail address to confirm (N8). */
    EMAIL_MISSING(HttpStatus.CONFLICT),
    EMAIL_ALREADY_CONFIRMED(HttpStatus.CONFLICT),
    /** F-010: wrong e-mail code; property {@code triesLeft}. */
    EMAIL_CODE_WRONG(HttpStatus.BAD_REQUEST),
    /** F-010: the e-mail code expired, was replaced, used up, or never asked for; all look the same from outside. */
    EMAIL_CODE_NOT_VALID(HttpStatus.BAD_REQUEST),
    /** F-025 (AC-11.2): the most people of the society use this address already. Names nobody. */
    EMAIL_SHARE_LIMIT(HttpStatus.CONFLICT),
    /** F-025 (AC-11.3): a person with a committee role shares his address with nobody. Names nobody. */
    EMAIL_COMMITTEE_SHARED(HttpStatus.CONFLICT),
    /** F-025: the new address is the one the person has already; nothing was sent. */
    EMAIL_UNCHANGED(HttpStatus.CONFLICT),
    /** F-025: the current address was not proved in this session within the last 15 minutes. */
    EMAIL_CHANGE_NOT_PROVED(HttpStatus.CONFLICT),
    /** B-046: the queue of messages of this server is full, nothing was saved; property {@code retryAfterSeconds}. */
    NOTIFICATIONS_BUSY(HttpStatus.SERVICE_UNAVAILABLE),
    /** F-010: a mandatory Category cannot be switched off (AC-9.3). */
    PREFERENCE_LOCKED(HttpStatus.BAD_REQUEST),
    /** F-010: no dues reminder for this flat; property {@code reason} ({@code NO_DUES}, {@code NOBODY}). */
    REMINDER_NOT_ALLOWED(HttpStatus.CONFLICT),
    /** B-004: dues reminders of the society are being sent; the answer comes at once, nobody waits for the lock. */
    REMINDERS_BUSY(HttpStatus.CONFLICT),
    /** F-010: a bulk reminder over more flats than allowed; property {@code max}. */
    TOO_MANY_FLATS(HttpStatus.BAD_REQUEST),
    /** F-012: an export of the same person is still being made, on this or another server (AC-11.7). */
    EXPORT_IN_PROGRESS(HttpStatus.CONFLICT),
    /** F-012: this server is making as many files as it may; property {@code retryAfterSeconds}. 429 and not 503: nothing is broken (AC-11.9). */
    EXPORT_SERVER_BUSY(HttpStatus.TOO_MANY_REQUESTS),
    /** F-012: more rows match than the file may hold; properties {@code limit} and {@code reason} ({@code PDF_ROWS}, {@code PAYMENT_ROWS}, {@code EXPENSE_ROWS}, {@code ROWS}). */
    EXPORT_TOO_LARGE(HttpStatus.BAD_REQUEST),
    /** B-083: the file was not ready within the time limit; the try counts. Property {@code reason} ({@code NO_PERIOD}) when there is no shorter period to choose. */
    EXPORT_TOOK_TOO_LONG(HttpStatus.UNPROCESSABLE_CONTENT),
    /** F-012: the export of a list that needs a period; properties {@code reason} ({@code MISSING}, {@code TOO_LONG}) and, for a long one, {@code maxDays}. */
    EXPORT_PERIOD_REQUIRED(HttpStatus.BAD_REQUEST),
    /** A programming error: tenant data was touched without a society context. Logged, never the client's fault. */
    SOCIETY_CONTEXT_MISSING(HttpStatus.INTERNAL_SERVER_ERROR),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    /** {@code urn:hsp:problem:validation-failed} */
    public String type() {
        return "urn:hsp:problem:" + name().toLowerCase().replace('_', '-');
    }

    public String titleKey() {
        return "error." + name() + ".title";
    }

    public String detailKey() {
        return "error." + name() + ".detail";
    }
}
