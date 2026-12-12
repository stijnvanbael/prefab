package be.appify.prefab.core.messaging;

import java.util.ArrayList;

/**
 * Describes a failure to read a message without leaking the message. The message of a decoding exception can quote
 * parts of the payload, such as the value that could not be converted, and payloads can contain personal data, so only
 * the exception types are reported.
 */
public final class FailureSummary {
    private FailureSummary() {
    }

    /**
     * Describes a failure by the types of the exception and its causes.
     *
     * @param failure the failure to describe
     * @return the exception types, outermost first, such as {@code A caused by B}
     */
    public static String of(Throwable failure) {
        var types = new ArrayList<String>();
        for (var current = failure; current != null && types.size() < 5; current = current.getCause()) {
            types.add(current.getClass().getName());
        }
        return String.join(" caused by ", types);
    }
}
