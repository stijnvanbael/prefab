package be.appify.prefab.streams.testformat;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.domain.Keyed;

/** A second event in the test-only {@link TextRecordFormat}, written by the sink of a test topology. */
@Event(topic = "alerts", format = TextRecordFormat.class)
public record Alert(String id, String level) implements Keyed<String> {
    @Override
    public String key() {
        return id;
    }
}
