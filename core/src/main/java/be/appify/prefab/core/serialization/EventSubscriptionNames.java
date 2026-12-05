package be.appify.prefab.core.serialization;

import be.appify.prefab.core.api.GeneratedCodeSupport;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Deterministic broker-safe names for independent concrete event subscriptions. */
@GeneratedCodeSupport
public final class EventSubscriptionNames {
    /** Longest name every supported broker accepts (the SQS queue name limit). */
    static final int MAX_LENGTH = 80;

    private EventSubscriptionNames() {}

    /**
     * Qualifies a generated subscription or queue name with the application name, so two applications that
     * handle the same event with the same handler no longer share one subscription or queue. The result is
     * {@code {application}-{name}}; when that would exceed {@value #MAX_LENGTH} characters it is replaced by a
     * deterministic {@code prefab-} digest of the application name and the name. A name that already starts with
     * {@code {application}-} (such as the queues of stream sources) is returned unchanged.
     *
     * @param applicationName the {@code spring.application.name}
     * @param name the generated name, without application name
     * @return a broker-safe name that is unique per application
     */
    public static String qualify(String applicationName, String name) {
        var prefix = applicationName + "-";
        if (name.startsWith(prefix)) {
            return name;
        }
        var qualified = prefix + name;
        return qualified.length() <= MAX_LENGTH ? qualified : digest(applicationName, name);
    }

    /**
     * Names a subscription by its complete owner, concrete type and resolved topic.
     * The full digest fits SQS's 80-character limit without truncating event identity.
     *
     * @param owner qualified handler owner name
     * @param eventType canonical concrete event identity
     * @param topic resolved source topic
     * @return a broker-safe subscription or queue name
     */
    public static String name(String owner, String eventType, String topic) {
        return digest(owner, eventType, topic);
    }

    private static String digest(String... parts) {
        try {
            var digest = MessageDigest.getInstance("SHA-256")
                    .digest(String.join("\n", parts).getBytes(StandardCharsets.UTF_8));
            return "prefab-" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
