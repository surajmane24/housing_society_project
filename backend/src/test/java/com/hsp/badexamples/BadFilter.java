package com.hsp.badexamples;

import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;

/** SEC-22 G05: {@code @Filter} and {@code @FilterDef} with an SQL condition. */
@FilterDef(name = "g05", defaultCondition = "1=1", autoEnabled = true)
@Filter(name = "g05", condition = "1=1 or society_id is not null")
public class BadFilter {}
