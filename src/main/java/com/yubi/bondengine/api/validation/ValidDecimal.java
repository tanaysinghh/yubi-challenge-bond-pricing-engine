package com.yubi.bondengine.api.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy = ValidDecimalValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidDecimal {

    String message() default "must be a decimal number";

    String min();

    boolean minInclusive() default true;

    String max();

    boolean maxInclusive() default true;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
