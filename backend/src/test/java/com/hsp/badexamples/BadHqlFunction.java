package com.hsp.badexamples;

import com.hsp.people.entity.Member;
import java.util.List;
import org.springframework.data.jpa.repository.Query;

/** SEC-22 G13: a SQL function inside JPQL; after F-024 this would set the society of row-level security. */
public interface BadHqlFunction {
    @Query("select m from Member m where function('set_config', 'hsp.society_id', :other, true) is not null")
    List<Member> switchRlsSociety(String other);

    @Query("select m from Member m where set_config('hsp.society_id', :other, true) is not null")
    List<Member> callWithoutFunction(String other);

    @Query("select m from Member m where sql('1=1')")
    List<Member> sqlFragment();
}
