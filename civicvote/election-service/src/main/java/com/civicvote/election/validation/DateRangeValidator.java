package com.civicvote.election.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class DateRangeValidator implements ConstraintValidator<ValidDateRange, DateRangeAware> {

    @Override
    public boolean isValid(DateRangeAware value, ConstraintValidatorContext context) {
        if (value == null || value.getStartDate() == null || value.getEndDate() == null) {
            return true; // null checks are handled by @NotNull on the fields (PATCH may omit them)
        }
        return value.getEndDate().isAfter(value.getStartDate());
    }
}
