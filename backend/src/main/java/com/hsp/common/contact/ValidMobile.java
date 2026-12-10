package com.hsp.common.contact;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** The value must be an Indian mobile number in any accepted notation (see {@link MobileNumber}). Null passes; add {@code @NotBlank}. */
@Documented
@Constraint(validatedBy = ValidMobileValidator.class)
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
public @interface ValidMobile {
    String message() default "{validation.mobile}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
