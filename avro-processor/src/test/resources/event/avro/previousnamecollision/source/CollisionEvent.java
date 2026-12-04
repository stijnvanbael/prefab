package event.avro;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.PreviousName;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "collision", format = AvroFormat.class)
public record CollisionEvent(@PreviousName("age") String name, int age, @PreviousName("x") String a, @PreviousName("x") String b) {
}
