package com.hsp.badexamples;

import org.hibernate.annotations.SQLRestriction;

/** Case 15: @SQLRestriction with another text than deleted_at IS NULL. */
@SQLRestriction("deleted_at IS NULL OR 1 = 1")
public class BadSqlRestrictionText {}
