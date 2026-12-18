-- TEST ONLY (F-024). test_record is a society table like every other: standard policy and the privileges its tests use.
-- DELETE is granted because NativeSqlTenancyIT runs a bulk JPQL delete against it (production society tables have no DELETE).
ALTER TABLE test_record ENABLE ROW LEVEL SECURITY;
CREATE POLICY society_isolation ON test_record FOR ALL TO PUBLIC
    USING (society_id = (SELECT hsp_rls.current_society())) WITH CHECK (society_id = (SELECT hsp_rls.current_society()));
GRANT SELECT, INSERT, UPDATE, DELETE ON test_record TO ${approle};

