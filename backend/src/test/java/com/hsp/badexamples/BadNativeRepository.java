package com.hsp.badexamples;

import org.springframework.data.jpa.repository.Query;

/** Plain interface on purpose (not a Spring Data repository, so it is never created). */
public interface BadNativeRepository {
    @Query(value = "select * from person", nativeQuery = true)
    Object byNative();
}
