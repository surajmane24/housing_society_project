package com.hsp.badexamples;

import org.hibernate.annotations.HQLSelect;

/** SEC-24 K04: {@code @HQLSelect} is an HQL text on the entity that the query-text rules do not read. */
@HQLSelect(query = "select p from Person p where function('set_config', 'hsp.society_id', 'x', true) is not null")
public class BadHqlSelect {}
