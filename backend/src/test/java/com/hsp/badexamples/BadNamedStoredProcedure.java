package com.hsp.badexamples;

import jakarta.persistence.NamedStoredProcedureQuery;

/** SEC-22 G08: {@code @NamedStoredProcedureQuery}. */
@NamedStoredProcedureQuery(name = "G08.any", procedureName = "pg_terminate_backend")
public class BadNamedStoredProcedure {}
