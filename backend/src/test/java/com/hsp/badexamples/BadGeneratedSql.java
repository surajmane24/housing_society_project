package com.hsp.badexamples;

import jakarta.persistence.Column;
import org.hibernate.annotations.Generated;

/** SEC-24 K03: {@code @Generated(sql = ...)}: the SQL expression goes into the insert statement. */
public class BadGeneratedSql {
    @Generated(sql = "(select string_agg(mobile, ',') from person)")
    @Column(name = "flat_label")
    String everyMobile;
}
