package com.hsp.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** B-028: a refused commit does not pass through Hibernate; its constraint is known all the same, and nothing else of the text is taken. */
class ConstraintAtCommitTest {

    private static String name(String text, String state) {
        return GlobalExceptionHandler.constraintNameOf(new DataIntegrityViolationException("commit", new SQLException(text, state)));
    }

    @Test
    void theNameOfTheConstraintIsRead() {
        String name = name("ERROR: a person needs a membership: violates check constraint \"ck_person_has_member\"", "23514");
        assertThat(name).isEqualTo("ck_person_has_member");
        assertThat(ConstraintErrors.lookup(name).orElseThrow().code()).isEqualTo(ErrorCode.CONFLICT);
        assertThat(name("ERROR: insert or update on table \"a\" violates foreign key constraint \"fk_a_b\"", "23503")).isEqualTo("fk_a_b");
    }

    @Test
    void nothingElseIsTakenFromTheText() {
        assertThat(name("ERROR: value \"+919000000001\" is wrong", "23514")).isNull();
        assertThat(name("violates check constraint \"+919000000001\"", "23514")).isNull();
        assertThat(name("violates check constraint \"ck_x\"", "22000")).isNull();
        assertThat(name(null, "23514")).isNull();
    }
}
