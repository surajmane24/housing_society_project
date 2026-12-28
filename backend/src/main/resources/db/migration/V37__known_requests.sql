-- P1 fix round, batch 5 (design 4 and 5.4, ADR-006 amendment 2026-12-28): what a request from a known device may use when other people used up the rest.

-- 1. B-095: whether a login code to a mailbox was asked for by a known request. Of the ten an hour, two are kept for those (hsp.notification.email.limits).
ALTER TABLE mail_address_attempt ADD COLUMN known boolean NOT NULL DEFAULT false;
