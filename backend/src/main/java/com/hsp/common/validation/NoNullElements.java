package com.hsp.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Collection;

/**
 * No element of the list is empty: <b>one</b> error at the list, however many elements are empty. Use it instead of {@code @NotNull} on the
 * element, which makes one error for each, and Hibernate Validator compares every error with all earlier ones (B-051: 40,000 empty elements
 * took 109 seconds). Null as the whole list passes; add {@code @NotNull} or {@code @NotEmpty} where the list is required.
 */
@Documented
@Constraint(validatedBy = NoNullElements.Check.class)
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
public @interface NoNullElements {
    String message() default "{validation.invalid}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /** Not {@code contains(null)}: {@code List.of(...)} throws there. */
    class Check implements ConstraintValidator<NoNullElements, Collection<?>> {
        @Override
        public boolean isValid(Collection<?> value, ConstraintValidatorContext context) {
            return value == null || value.stream().noneMatch(java.util.Objects::isNull);
        }
    }
}
