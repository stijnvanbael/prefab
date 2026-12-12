package be.appify.prefab.core.messaging;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.util.unit.DataSize;

/**
 * The largest message payload that a consumer decodes. Consumers check the size of the raw payload before they parse
 * it, so that an oversized message from a compromised producer, or from a topic that is writable by more parties than
 * intended, cannot exhaust memory.
 *
 * @param maxBytes the largest accepted payload, in bytes
 */
public record PayloadLimit(long maxBytes) {

    /**
     * Validates the limit.
     *
     * @param maxBytes the largest accepted payload, in bytes
     */
    public PayloadLimit {
        if (maxBytes < 1) {
            throw new IllegalArgumentException("A payload limit must be positive but was " + maxBytes + " bytes");
        }
    }

    /**
     * Creates a limit from a data size.
     *
     * @param size the largest accepted payload
     * @return the limit
     */
    public static PayloadLimit of(DataSize size) {
        return new PayloadLimit(size.toBytes());
    }

    /**
     * Reads a limit from a property such as {@code 512KB} or {@code 2MB}.
     *
     * @param environment the environment that holds the property
     * @param property    the name of the property
     * @param fallback    the limit when the property is not set
     * @return the configured limit
     * @throws IllegalArgumentException if the configured size is not positive
     */
    public static PayloadLimit configured(Environment environment, String property, DataSize fallback) {
        var size = Binder.get(environment).bind(property, DataSize.class).orElse(fallback);
        if (size.toBytes() < 1) {
            throw new IllegalArgumentException("%s must be positive but was %s".formatted(property, size));
        }
        return of(size);
    }

    /**
     * Checks the size of a binary payload.
     *
     * @param payload the raw payload
     * @throws PayloadTooLargeException if the payload is larger than the limit
     */
    public void check(byte[] payload) {
        check(payload.length);
    }

    /**
     * Checks the size of a text payload as UTF-8, without encoding it unless its size is close to the limit.
     *
     * @param payload the raw payload
     * @throws PayloadTooLargeException if the payload is larger than the limit
     */
    public void check(String payload) {
        // A character takes between one and three bytes in UTF-8, or four for a surrogate pair of two chars.
        if (payload.length() > maxBytes) {
            throw new PayloadTooLargeException(payload.length(), maxBytes);
        }
        if (payload.length() * 3L > maxBytes) {
            check(payload.getBytes(StandardCharsets.UTF_8).length);
        }
    }

    /**
     * Checks a payload size.
     *
     * @param size the size of the raw payload, in bytes
     * @throws PayloadTooLargeException if the size is larger than the limit
     */
    public void check(long size) {
        if (size > maxBytes) {
            throw new PayloadTooLargeException(size, maxBytes);
        }
    }
}
