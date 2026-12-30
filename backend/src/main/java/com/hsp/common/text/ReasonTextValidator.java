package com.hsp.common.text;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** One error for each reason, with the same message keys as {@link ReasonRules#check}. */
public class ReasonTextValidator implements ConstraintValidator<ReasonText, String> {

    private int min;
    private int max;

    @Override
    public void initialize(ReasonText annotation) {
        this.min = annotation.min();
        this.max = annotation.max();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        String key = ReasonRules.problem(value, min, max);
        if (key == null) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate("{" + key + "}").addConstraintViolation();
        return false;
    }
}
