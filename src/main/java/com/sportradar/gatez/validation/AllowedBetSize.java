package com.sportradar.gatez.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.*;

@Documented
@Constraint(validatedBy = AllowedBetSizeValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface AllowedBetSize {

    String message() default "Stake must be one of the allowed bet sizes";

    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
