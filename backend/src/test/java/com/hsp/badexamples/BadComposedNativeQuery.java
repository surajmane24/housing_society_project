package com.hsp.badexamples;

import com.hsp.people.entity.Member;
import java.util.List;

/**
 * SEC-22 G09: a native query through a composed annotation (Spring Data reads {@code @Query} as a merged annotation). The
 * annotation type is declared in another file on purpose, as if it came from a shared module.
 */
public interface BadComposedNativeQuery {
    @BadComposedNative
    List<Member> everyMemberOfEverySociety();
}
