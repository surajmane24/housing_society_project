package com.hsp.badexamples;

import com.hsp.people.entity.Member;
import jakarta.persistence.OneToMany;
import java.util.List;
import org.hibernate.annotations.SQLDeleteAll;

/** SEC-22 G03: {@code @SQLDeleteAll} carries SQL text. */
public class BadSqlDeleteAll {
    @OneToMany
    @SQLDeleteAll(sql = "delete from society_member")
    List<Member> members;
}
