package com.sportradar.gatez.service.simulation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import jakarta.validation.metadata.ConstraintDescriptor;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Programmatic, config-driven spin-count check for the simulation endpoints. Bean Validation's
 * {@code @Max} arg must be a compile-time constant and cannot read {@link SimulatorConfig#getMaxSpins()}
 * at runtime, so the controller keeps a loose {@code @Max} backstop and delegates the authoritative,
 * message-bearing cap here.
 *
 * <p>On violation this throws a {@link ConstraintViolationException} whose property path renders as
 * {@code <endpoint>.spins} (e.g. {@code stats.spins}), so it is handled by the existing
 * {@code GlobalExceptionHandler.handleConstraintViolation} and surfaces to the frontend in the same
 * {@code { "<path>": "<message>" }} 400 shape its error parser already understands &mdash; no new
 * handler, no contract change.
 */
@Component
public class SimulationParamValidator {

    private final SimulatorConfig config;

    public SimulationParamValidator(SimulatorConfig config) {
        this.config = config;
    }

    /**
     * Enforce the configured spins cap. {@code paramPath} is the dotted path used in the 400 body,
     * e.g. {@code "stats.spins"} or {@code "parSheet.spins"}.
     */
    public void validateSpins(int spins, String paramPath) {
        int max = config.getMaxSpins();
        if (spins > max) {
            String message = "Spins cannot exceed " + String.format("%,d", max);
            throw new ConstraintViolationException(Set.of(new SimpleViolation(paramPath, message)));
        }
    }

    /**
     * Minimal {@link ConstraintViolation} carrying only what {@code GlobalExceptionHandler} reads:
     * the property path and the message. Everything else is unused by the handler and returns null.
     */
    private record SimpleViolation(String path, String message) implements ConstraintViolation<Object> {

        @Override
        public String getMessage() {
            return message;
        }

        @Override
        public Path getPropertyPath() {
            return PathImpl.of(path);
        }

        @Override public String getMessageTemplate() { return message; }
        @Override public Object getRootBean() { return null; }
        @Override public Class<Object> getRootBeanClass() { return null; }
        @Override public Object getLeafBean() { return null; }
        @Override public Object[] getExecutableParameters() { return new Object[0]; }
        @Override public Object getExecutableReturnValue() { return null; }
        @Override public Object getInvalidValue() { return null; }
        @Override public ConstraintDescriptor<?> getConstraintDescriptor() { return null; }
        @Override public <U> U unwrap(Class<U> type) { return type.cast(this); }
    }

    /**
     * A {@link Path} whose {@code toString()} is the dotted param path. The handler only calls
     * {@code getPropertyPath().toString()}, so iteration need not be supported.
     */
    private record PathImpl(String value) implements Path {

        static PathImpl of(String value) {
            return new PathImpl(value);
        }

        @Override
        public java.util.Iterator<Node> iterator() {
            return java.util.Collections.emptyIterator();
        }

        @Override
        public String toString() {
            return value;
        }
    }
}
