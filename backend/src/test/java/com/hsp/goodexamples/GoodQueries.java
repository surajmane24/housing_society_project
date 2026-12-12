package com.hsp.goodexamples;

import com.hsp.people.entity.Member;
import java.util.List;
import org.springframework.data.jpa.repository.Query;

/** Ordinary queries that every rule on query texts must let through (a rule that is too wide stops slice B). Never created. */
public interface GoodQueries {

    @Query("select m from Member m join m.person p where lower(p.name) like lower(concat('%', :text, '%')) and m.status = :status")
    List<Member> byPersonName(String text, String status);

    @Query("select count(m) from Member m where m.id in (select x.id from Member x where x.status = 'from Person, Society (sql)')")
    long count();

    @Query("select new com.hsp.people.dto.MemberSummary(m.id, coalesce(m.name, ''), size(m.roles)) from Member m order by m.id")
    List<Object> summaries();
}
