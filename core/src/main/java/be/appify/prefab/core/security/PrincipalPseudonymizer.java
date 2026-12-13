package be.appify.prefab.core.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Replaces the identifier of a principal by a keyed hash, so that events of one principal can be correlated without
 * the log holding who that is.
 *
 * <p>The hash is an HMAC-SHA-256 truncated to 12 hexadecimal characters. Without the key it cannot be reversed or
 * recomputed from a guessed name, which a plain hash of an e-mail address or user name could be.</p>
 */
final class PrincipalPseudonymizer {
    private static final String ALGORITHM = "HmacSHA256";
    private static final int PSEUDONYM_BYTES = 6;
    private static final int GENERATED_KEY_BYTES = 32;

    private final SecretKeySpec key;

    private PrincipalPseudonymizer(byte[] key) {
        this.key = new SecretKeySpec(key, ALGORITHM);
    }

    /**
     * Creates a pseudonymizer with the configured key.
     *
     * @param key
     *         the secret, not blank
     * @return the pseudonymizer
     */
    static PrincipalPseudonymizer withKey(String key) {
        return new PrincipalPseudonymizer(key.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Creates a pseudonymizer with a random key. Pseudonyms then differ per application start and per instance.
     *
     * @return the pseudonymizer
     */
    static PrincipalPseudonymizer random() {
        var bytes = new byte[GENERATED_KEY_BYTES];
        new SecureRandom().nextBytes(bytes);
        return new PrincipalPseudonymizer(bytes);
    }

    /**
     * Pseudonymizes a principal.
     *
     * @param principal
     *         the principal, as a user name or client key
     * @return the pseudonym
     */
    String of(String principal) {
        try {
            var mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            var digest = mac.doFinal(principal.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, PSEUDONYM_BYTES);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot pseudonymize a principal with " + ALGORITHM, e);
        }
    }
}
