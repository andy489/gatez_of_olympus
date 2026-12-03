package com.sportradar.gatez.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class AllowedBetSizeValidator implements ConstraintValidator<AllowedBetSize, Number> {

    private static final Set<BigDecimal> ALLOWED = Stream.of(
            "0.20", "0.40", "0.60", "0.80", "1.00",
            "2.00", "3.00", "4.00", "5.00", "6.00", "7.00", "8.00", "9.00", "10.00",
            "12.00", "14.00", "16.00", "18.00", "20.00",
            "30.00", "40.00", "50.00", "60.00", "70.00", "80.00", "90.00", "100.00",
            "120.00", "140.00", "160.00", "180.00", "200.00"
    ).map(BigDecimal::new).collect(Collectors.toUnmodifiableSet());

    public static final List<Double> ALLOWED_SORTED = ALLOWED.stream()
            .sorted(Comparator.naturalOrder())
            .map(BigDecimal::doubleValue)
            .collect(Collectors.toUnmodifiableList());

    @Override
    public boolean isValid(Number value, ConstraintValidatorContext context) {
        if (value == null) return true;
        BigDecimal stake = BigDecimal.valueOf(value.doubleValue()).stripTrailingZeros();
        return ALLOWED.stream().anyMatch(a -> a.compareTo(stake) == 0);
    }
}
