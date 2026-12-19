package com.hsp.common.text;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The text has no control or format character (see {@link TextRules}); with {@code startsWithLetterOrDigit} it also starts
 * with a letter or a digit. Null passes; add {@code @NotBlank} where the value is required. Use on every name or label field.
 */
@Documented
@Constraint(validatedBy = SafeTextValidator.class)
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
public @interface SafeText {
    String message() default "{validation.text}";

    boolean startsWithLetterOrDigit() default false;

    /** D-20: U+000A and U+000D are allowed (a multi-line note); every other control or format character stays refused. */
    boolean allowLineBreaks() default false;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
