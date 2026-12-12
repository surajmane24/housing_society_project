package com.hsp.badexamples;

import org.hibernate.annotations.View;

/** SEC-22 G04: {@code @View}: the entity is a SQL query. */
@View(query = "select id, society_id from society_member")
public class BadView {}
