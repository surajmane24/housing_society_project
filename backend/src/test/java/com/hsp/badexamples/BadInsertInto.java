package com.hsp.badexamples;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** SEC-22 G31: {@code insert into Society}: neither from, join, update nor a comma. */
public interface BadInsertInto {
    @Modifying
    @Query("insert into Society (id, name) select m.id, 'copy' from Member m")
    int copy();
}
