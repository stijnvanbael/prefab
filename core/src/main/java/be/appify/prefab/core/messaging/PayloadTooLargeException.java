package be.appify.prefab.core.messaging;

/**
 * Thrown when a message payload is larger than the configured limit of its platform. The message states the sizes and
 * never the content of the payload, which can contain personal data.
 *
 * <p>The failure is permanent: retrying the same message cannot succeed, so consumers hand it to the dead-letter
 * topic or queue without delay.
 */
public class PayloadTooLargeException extends RuntimeException {

    private final long size;
    private final long limit;

    /**
     * Constructs the exception.
     *
     * @param size  the size of the rejected payload, in bytes
     * @param limit the largest accepted size, in bytes
     */
    public PayloadTooLargeException(long size, long limit) {
        super("Message payload of %d bytes exceeds the limit of %d bytes".formatted(size, limit));
        this.size = size;
        this.limit = limit;
    }

    /**
     * Returns the size of the rejected payload.
     *
     * @return the size in bytes
     */
    public long size() {
        return size;
    }

    /**
     * Returns the largest accepted size.
     *
     * @return the limit in bytes
     */
    public long limit() {
        return limit;
    }
}
