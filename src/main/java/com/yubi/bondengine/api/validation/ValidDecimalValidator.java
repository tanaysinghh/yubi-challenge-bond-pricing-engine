package com.yubi.bondengine.api.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.math.BigDecimal;

public final class ValidDecimalValidator implements ConstraintValidator<ValidDecimal, String> {

    public static final int MAX_LENGTH = 64;
    public static final int MAX_SCALE = 40;

    private BigDecimal min;
    private boolean minInclusive;
    private BigDecimal max;
    private boolean maxInclusive;

    @Override
    public void initialize(ValidDecimal annotation) {
        min = new BigDecimal(annotation.min());
        minInclusive = annotation.minInclusive();
        max = new BigDecimal(annotation.max());
        maxInclusive = annotation.maxInclusive();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        String reason = check(value);
        if (reason == null) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(reason).addConstraintViolation();
        return false;
    }

    private String check(String text) {
        String trimmed = text.strip();
        if (trimmed.isEmpty() || trimmed.length() > MAX_LENGTH) {
            return "must be a decimal number of at most " + MAX_LENGTH + " characters";
        }
        BigDecimal value;
        try {
            value = new BigDecimal(trimmed);
        } catch (NumberFormatException notANumber) {
            return "must be a decimal number";
        }
        if (value.scale() > MAX_SCALE) {
            return "must have at most " + MAX_SCALE + " decimal places";
        }
        int lower = value.compareTo(min);
        int upper = value.compareTo(max);
        if (lower < 0 || (lower == 0 && !minInclusive) || upper > 0 || (upper == 0 && !maxInclusive)) {
            return "must be in " + (minInclusive ? "[" : "(") + min.toPlainString() + ", "
                    + max.toPlainString() + (maxInclusive ? "]" : ")");
        }
        return null;
    }
}
