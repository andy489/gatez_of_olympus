package com.sportradar.gatez.config;

import com.sportradar.gatez.service.simulation.SimulatorConfig;
import com.sportradar.gatez.validation.AllowedBetSizeValidator;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ValidationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    public static final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private final SimulatorConfig simulatorConfig;

    public GlobalExceptionHandler(SimulatorConfig simulatorConfig) {
        this.simulatorConfig = simulatorConfig;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationExceptions(MethodArgumentNotValidException ex) {

        Map<String, String> errors = new LinkedHashMap<>();

        ex.getBindingResult().getAllErrors().forEach((error) -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, errorMessage);
        });

        return new ResponseEntity<>(errors, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraintViolation(ConstraintViolationException ex) {

        Map<String, Object> errorResponse = new LinkedHashMap<>();
        errorResponse.put("timestamp", ZonedDateTime.now().format(formatter));
        errorResponse.put("status", HttpStatus.BAD_REQUEST.value());
        errorResponse.put("error", "Bad Request");

        // Per-field messages (e.g. {"spin.stake": "Stake must be one of the allowed bet sizes"}).
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        boolean stakeViolation = false;
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            String path = violation.getPropertyPath().toString();
            fieldErrors.put(path, violation.getMessage());
            if (path.toLowerCase().endsWith("stake")) {
                stakeViolation = true;
            }
        }

        errorResponse.put("message", fieldErrors.values().stream().findFirst()
                .orElse("Request validation failed"));
        errorResponse.put("fieldErrors", fieldErrors);

        // When a stake failed the allowed-bet rule, spell out every acceptable value so the caller can
        // correct it without guessing (the UI surfaces this directly).
        if (stakeViolation) {
            errorResponse.put("allowedStakes", AllowedBetSizeValidator.ALLOWED_SORTED);
            errorResponse.put("allowedStakesDisplay", AllowedBetSizeValidator.ALLOWED_DISPLAY);
        }

        return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
    }

    /**
     * A required query parameter was omitted entirely (e.g. {@code GET /slot/spin} with no stake). Spring's
     * default renders a bare 400 with no message; produce a helpful one with examples instead.
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> handleMissingParam(MissingServletRequestParameterException ex) {
        Map<String, Object> errorResponse = new LinkedHashMap<>();
        errorResponse.put("timestamp", ZonedDateTime.now().format(formatter));
        errorResponse.put("status", HttpStatus.BAD_REQUEST.value());
        errorResponse.put("error", "Bad Request");

        String paramName = ex.getParameterName();
        errorResponse.put("message", String.format("Required parameter '%s' is missing. %s",
                paramName, guidanceFor(paramName)));
        attachExamples(errorResponse, paramName);
        return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
    }

    /**
     * A bean-validation call threw rather than returning false (HV000028) — e.g. an unparseable numeric
     * stake like {@code NaN} the frontend sends for an empty field. Treat it as a clean 400 with the same
     * stake guidance and allowed-value list, never a 500.
     */
    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<Map<String, Object>> handleValidationException(ValidationException ex) {
        Map<String, Object> errorResponse = new LinkedHashMap<>();
        errorResponse.put("timestamp", ZonedDateTime.now().format(formatter));
        errorResponse.put("status", HttpStatus.BAD_REQUEST.value());
        errorResponse.put("error", "Bad Request");
        errorResponse.put("message", "The stake is not a valid number. " + guidanceFor("stake"));
        errorResponse.put("allowedStakes", AllowedBetSizeValidator.ALLOWED_SORTED);
        errorResponse.put("allowedStakesDisplay", AllowedBetSizeValidator.ALLOWED_DISPLAY);
        return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNoResourceFound(NoResourceFoundException ex) {

        Map<String, Object> errorResponse = new LinkedHashMap<>();

        errorResponse.put("timestamp", ZonedDateTime.now().format(formatter));
        errorResponse.put("status", HttpStatus.NOT_FOUND.value());
        errorResponse.put("error", "Not Found");
        errorResponse.put("message", String.format("Path '%s' not found", ex.getResourcePath()));
        errorResponse.put("path", ex.getResourcePath());

        return new ResponseEntity<>(errorResponse, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex) {

        Map<String, Object> errorResponse = new LinkedHashMap<>();
        errorResponse.put("timestamp", ZonedDateTime.now().format(formatter));
        errorResponse.put("status", HttpStatus.BAD_REQUEST.value());
        errorResponse.put("error", "Bad Request");

        String paramName = ex.getName();

        String message = createHelpfulMessage(paramName, ex.getValue());
        errorResponse.put("message", message);

        attachExamples(errorResponse, paramName);

        return new ResponseEntity<>(errorResponse, HttpStatus.BAD_REQUEST);
    }

    /** Attaches per-parameter valid examples / constraints (and the full allowed-stake list for stake). */
    private void attachExamples(Map<String, Object> errorResponse, String paramName) {
        Map<String, Object> examples = new LinkedHashMap<>();

        switch (paramName) {
            case "spins":
                examples.put("validExamples", Arrays.asList("1000", "50000", "1000000"));
                examples.put("constraints", String.format("Integer between %,d and %,d",
                        simulatorConfig.getMinSpins(), simulatorConfig.getMaxSpins()));
                break;
            case "stake":
                examples.put("validExamples", Arrays.asList("0.20", "1.00", "50.00"));
                examples.put("constraints", "One of the fixed allowed bet sizes");
                examples.put("allowedStakes", AllowedBetSizeValidator.ALLOWED_SORTED);
                examples.put("allowedStakesDisplay", AllowedBetSizeValidator.ALLOWED_DISPLAY);
                break;
            default:
                break;
        }

        if (!examples.isEmpty()) {
            errorResponse.put("examples", examples);
        }
    }

    /** One-line guidance for a parameter, reused by the missing-param and type-mismatch handlers. */
    private String guidanceFor(String paramName) {
        return switch (paramName) {
            case "spins" -> String.format("Provide a whole number between %,d and %,d.",
                    simulatorConfig.getMinSpins(), simulatorConfig.getMaxSpins());
            case "stake" -> "Provide one of the allowed bet sizes: " + AllowedBetSizeValidator.ALLOWED_DISPLAY + ".";
            default -> "Please check the parameter format.";
        };
    }

    /** Last-resort handler so no request falls through to a bare, uninformative 500. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception ex) {
        Map<String, Object> errorResponse = new LinkedHashMap<>();
        errorResponse.put("timestamp", ZonedDateTime.now().format(formatter));
        errorResponse.put("status", HttpStatus.INTERNAL_SERVER_ERROR.value());
        errorResponse.put("error", "Internal Server Error");
        errorResponse.put("message", "An unexpected error occurred while processing the request: "
                + ex.getClass().getSimpleName()
                + (ex.getMessage() != null ? " — " + ex.getMessage() : ""));
        return new ResponseEntity<>(errorResponse, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private String createHelpfulMessage(String paramName, Object invalidValue) {
        String baseMessage = String.format(
                "The value '%s' is not valid for parameter '%s'.",
                invalidValue != null ? invalidValue.toString() : "null",
                paramName
        );

        return switch (paramName) {
            case "spins" -> baseMessage + String.format(" Please provide a whole number between %,d and %,d.",
                    simulatorConfig.getMinSpins(), simulatorConfig.getMaxSpins());
            case "stake" -> baseMessage + " Please provide one of the allowed bet sizes: "
                    + AllowedBetSizeValidator.ALLOWED_DISPLAY + ".";
            default -> baseMessage + " Please check the parameter format.";
        };
    }
}
