package com.hsp.common.contact;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ValidIndianPhoneValidator implements ConstraintValidator<ValidIndianPhone, String> {
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value == null || value.isBlank() || IndianPhone.normalise(value.trim()).isPresent();
    }
}
