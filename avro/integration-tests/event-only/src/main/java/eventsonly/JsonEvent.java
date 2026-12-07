package eventsonly;

import be.appify.prefab.core.annotations.Event;

@Event(topic = "json")
public record JsonEvent(String value) {
}
