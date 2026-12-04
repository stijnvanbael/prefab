package event.avro;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "inherited", format = AvroFormat.class)
public abstract class SuperType {
    private String superField;

    public SuperType(String superField) {
        this.superField = superField;
    }

    public String superField() {
        return superField;
    }
}