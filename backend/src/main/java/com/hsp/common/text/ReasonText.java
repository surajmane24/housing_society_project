package com.hsp.common.text;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A required reason (B-055, B-057): 5 to 200 characters by {@link ReasonRules}. The record that carries it cleans it in its constructor
 * ({@code reason = ReasonRules.clean(reason);}), so what is checked is what is stored; {@code ReasonFieldsTest} looks at every form.
 */
@Documented
@Constraint(validatedBy = ReasonTextValidator.class)
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
public @interface ReasonText {
    String message() default "{validation.size}";

    int min() default ReasonRules.MIN;

    int max() default ReasonRules.MAX;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
