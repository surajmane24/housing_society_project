package com.hsp.badexamples;

import org.hibernate.annotations.NamedNativeQuery;

/** SEC-22 G01: two Hibernate named native queries; the compiler wraps them in a container annotation. No @Entity, never read by Hibernate. */
@NamedNativeQuery(name = "G01.a", query = "select * from person")
@NamedNativeQuery(name = "G01.b", query = "select * from society_member")
public class BadHibernateNamedNativeQueries {}
