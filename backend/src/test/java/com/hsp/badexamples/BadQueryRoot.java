package com.hsp.badexamples;

import org.springframework.data.jpa.repository.Query;

/** Case 19: a @Query that starts from Person next to Member, in an ordinary repository. Plain interface, never created. */
public interface BadQueryRoot {
    @Query("select m from Member m, Person p where m.person = p")
    Object allPeople();
}
