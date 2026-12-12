package com.hsp.common.contact;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

class ValidMobileValidator implements ConstraintValidator<ValidMobile, String> {
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value == null || MobileNumber.parse(value).isPresent();
    }
}
