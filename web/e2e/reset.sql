-- Puts the test data back to "just after the set-up step": the first admin is Invited again, all sessions and login
-- codes are gone (so the limits of BR-6 start from zero). The audit log is append-only and stays.
DELETE FROM refresh_token;
DELETE FROM login_session;
DELETE FROM login_code;
DELETE FROM login_failure; -- the wrong codes per network address (BR-6): without this, repeated runs in one hour meet the limit
DELETE FROM mail_address_attempt; -- F-025: ten login codes an hour to one mailbox, the same reason
DELETE FROM upload_attempt; -- F-009 (B-063): 60 tries to upload an hour for one person, the same reason
UPDATE person SET name = 'Asha Patil', language = 'en', email = 'u9000000101@example.in', email_confirmed_at = NULL WHERE mobile = '+919000000101';
UPDATE society_member
   SET status = 'INVITED', activated_at = NULL, first_login_at = NULL, last_login_at = NULL,
       invite_expires_at = now() + interval '30 days'
 WHERE person_id IN (SELECT id FROM person WHERE mobile = '+919000000101');
-- F-005: no payments, dues or credits left over (children first: allocations, then what they point to)
DELETE FROM money_allocation; DELETE FROM flat_credit; DELETE FROM flat_due; DELETE FROM payment; DELETE FROM opening_balance; DELETE FROM opening_balance_setup;
-- F-004, F-006: no bills, one-time charges, runs, heads or settings left over from an earlier run (children first); billing.spec.ts removes its own flats
DELETE FROM bill_late_fee; DELETE FROM bill_line; DELETE FROM bill; DELETE FROM one_time_charge; DELETE FROM bill_run_skip; DELETE FROM bill_run; DELETE FROM bill_sequence;
DELETE FROM charge_head_flat; DELETE FROM charge_rate; DELETE FROM charge_head; DELETE FROM billing_settings;
