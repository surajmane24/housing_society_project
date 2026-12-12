package com.hsp.badexamples;

import java.util.List;
import org.springframework.data.jpa.repository.Query;

/** SEC-22 G28: a comma without a space before the entity name. */
public interface BadCommaWithoutSpace {
    @Query("select p from Member m,Person p")
    List<Object> everyone();
}
