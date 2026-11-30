package be.appify.prefab.streams.testformat;

import be.appify.prefab.core.annotations.StreamState;
import be.appify.prefab.core.domain.Keyed;

/** State of the tests that is stored in the test-only {@link TextRecordFormat}. */
@StreamState(format = TextRecordFormat.class)
public record Tally(String id, int readings) implements Keyed<String> {
    @Override
    public String key() {
        return id;
    }
}
