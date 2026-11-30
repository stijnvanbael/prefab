package be.appify.prefab.streams.testformat;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.domain.Keyed;

/** An event that is written in the test-only {@link TextRecordFormat}. */
@Event(topic = "readings", format = TextRecordFormat.class)
public record Reading(String id, int celsius) implements Keyed<String> {
    @Override
    public String key() {
        return id;
    }
}
