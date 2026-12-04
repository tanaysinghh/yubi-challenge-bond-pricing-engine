package com.yubi.bondengine.api.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

public final class ValidDateValidator implements ConstraintValidator<ValidDate, String> {

    public static final LocalDate EARLIEST = LocalDate.of(1900, 1, 1);
    public static final LocalDate LATEST = LocalDate.of(2200, 12, 31);

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        String trimmed = value.strip();
        if (trimmed.length() != 10) {
            return false;
        }
        try {
            LocalDate date = LocalDate.parse(trimmed);
            return !date.isBefore(EARLIEST) && !date.isAfter(LATEST);
        } catch (DateTimeParseException invalid) {
            return false;
        }
    }
}
