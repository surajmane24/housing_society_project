package com.hsp.common.text;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class SafeTextValidator implements ConstraintValidator<SafeText, String> {

    private boolean startsWithLetterOrDigit;
    private boolean allowLineBreaks;

    @Override
    public void initialize(SafeText annotation) {
        this.startsWithLetterOrDigit = annotation.startsWithLetterOrDigit();
        this.allowLineBreaks = annotation.allowLineBreaks();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isEmpty()) {
            return true;
        }
        String text = value.strip();
        return (allowLineBreaks ? TextRules.isSafe(value, true) : TextRules.isSafe(value)) && (!startsWithLetterOrDigit || text.isEmpty() || TextRules.startsWithLetterOrDigit(text));
    }
}
