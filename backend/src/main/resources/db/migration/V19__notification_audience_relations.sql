-- F-010 T-E0 (Manager ruling 4a, rule R-6a; security SEC-1 of slice A): the link relations by which a person was selected for a
-- Notification ("audience relations"): OWNER, TENANT, FAMILY as a sorted comma list, empty = any link (rules that name persons or
-- roles, and every row written before V19). An Inbox item of a relation-bound Category (BILLS_PAYMENTS) with a flat is shown only
-- while the person has a current link to that flat with one of these relations (InboxItemRepository); other items keep BR-17.
-- Columns only: no new table, the row-level security, grants and RlsInventoryIT lines of V18 cover them. A constant default makes
-- the ALTER a catalogue change on PostgreSQL 16 (no table rewrite).

ALTER TABLE notification ADD COLUMN audience_relations varchar(40) NOT NULL DEFAULT '';
ALTER TABLE notification ADD CONSTRAINT ck_notification_audience_relations
    CHECK (audience_relations ~ '^((OWNER|TENANT|FAMILY)(,(OWNER|TENANT|FAMILY)){0,2})?$');

ALTER TABLE inbox_item ADD COLUMN audience_relations varchar(40) NOT NULL DEFAULT '';
ALTER TABLE inbox_item ADD CONSTRAINT ck_inbox_item_audience_relations
    CHECK (audience_relations ~ '^((OWNER|TENANT|FAMILY)(,(OWNER|TENANT|FAMILY)){0,2})?$');
