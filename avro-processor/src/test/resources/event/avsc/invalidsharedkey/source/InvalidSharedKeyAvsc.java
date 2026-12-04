package event.avsc.invalidsharedkey;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.PartitioningKey;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "invalid-shared-key", format = AvroFormat.class)
@Avsc("event/avsc/simple/source/SimpleAvscEvent.avsc")
public interface InvalidSharedKeyAvsc {
    @PartitioningKey
    String missing();
}
