package be.appify.prefab.core.stream;

/**
 * A message pushed to the subscribers of a stream, independent of how a frontend delivers it.
 *
 * @param event    the event name, for example the name of an SSE event
 * @param data     the payload; the frontend decides how to serialise it
 * @param terminal whether this is the last message of the stream, after which subscribers are done
 */
public record StreamMessage(String event, Object data, boolean terminal) {
}
