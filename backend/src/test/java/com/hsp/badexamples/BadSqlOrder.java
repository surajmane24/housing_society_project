package com.hsp.badexamples;

import com.hsp.people.entity.Member;
import jakarta.persistence.OneToMany;
import java.util.List;
import org.hibernate.annotations.SQLOrder;

/** SEC-22 G06: {@code @SQLOrder} carries SQL text. */
public class BadSqlOrder {
    @OneToMany
    @SQLOrder("(select count(*) from person)")
    List<Member> members;
}
