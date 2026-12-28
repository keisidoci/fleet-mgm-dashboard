package com.fleet.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Clock;
import java.time.Year;

class NotFutureYearValidator implements ConstraintValidator<NotFutureYear, Integer> {

    private final Clock clock;

    NotFutureYearValidator(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean isValid(Integer value, ConstraintValidatorContext context) {
        return value == null || value <= Year.now(clock).getValue();
    }
}
