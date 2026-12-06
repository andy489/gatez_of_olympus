package com.radar.gatez.validation;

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
    ).map(BigDecimal::new).map(BigDecimal::stripTrailingZeros).collect(Collectors.toUnmodifiableSet());

    public static final List<Double> ALLOWED_SORTED = ALLOWED.stream()
            .sorted(Comparator.naturalOrder())
            .map(BigDecimal::doubleValue)
            .collect(Collectors.toUnmodifiableList());

    /** The 32 allowed stake values as a display string, e.g. "0.20, 0.40, …, 200.00". Shared with the
     *  error handler so the API and the thrown message cite exactly the same list. */
    public static final String ALLOWED_DISPLAY = ALLOWED.stream()
            .sorted(Comparator.naturalOrder())
            .map(b -> b.setScale(2, java.math.RoundingMode.UNNECESSARY).toPlainString())
            .collect(Collectors.joining(", "));

    @Override
    public boolean isValid(Number value, ConstraintValidatorContext context) {
        if (value == null) return true;
        double d = value.doubleValue();
        // Guard non-finite inputs (e.g. the frontend sends stake=NaN when the field is empty): compare
        // without constructing a BigDecimal, which would throw NumberFormatException on NaN/Infinity and
        // surface as an opaque 500 instead of a clean validation failure.
        if (Double.isNaN(d) || Double.isInfinite(d)) {
            rejectWith(context, "The stake is not a valid number.");
            return false;
        }
        BigDecimal stake = BigDecimal.valueOf(d).stripTrailingZeros();
        // ALLOWED entries are pre-stripped, so an exact-scale-insensitive match is an O(1) hash lookup.
        if (ALLOWED.contains(stake)) {
            return true;
        }
        rejectWith(context, "Stake " + stake.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
                + " is not an allowed bet size.");
        return false;
    }

    /**
     * Replace the generic default message with one that names the rejected value and spells out every
     * acceptable stake, so the violation message is self-explanatory wherever it surfaces (the API
     * {@code message}/{@code fieldErrors}, Swagger, and the UI error box) without the caller having to
     * read a separate {@code allowedStakes} field. Cites the same {@link #ALLOWED_DISPLAY} list as the
     * error handler, so the two can never drift.
     */
    private void rejectWith(ConstraintValidatorContext context, String reason) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(
                        reason + " Allowed bet sizes are: " + ALLOWED_DISPLAY + ".")
                .addConstraintViolation();
    }
}
