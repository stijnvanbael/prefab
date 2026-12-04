package event.avro;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "inherited", format = AvroFormat.class)
public class InheritEvent extends SuperType {
    private String subField;

    public InheritEvent(String superField, String subField) {
        super(superField);
        this.subField = subField;
    }

    public String subField() {
        return subField;
    }
}