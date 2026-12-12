package com.hsp.badexamples;

import com.hsp.people.entity.Member;
import jakarta.persistence.ManyToOne;
import org.hibernate.annotations.JoinColumnOrFormula;
import org.hibernate.annotations.JoinFormula;

/** SEC-22 G02: {@code @JoinFormula} inside {@code @JoinColumnOrFormula}. */
public class BadJoinColumnOrFormula {
    @ManyToOne
    @JoinColumnOrFormula(formula = @JoinFormula(value = "(select m.id from society_member m limit 1)", referencedColumnName = "id"))
    Member anyMember;
}
