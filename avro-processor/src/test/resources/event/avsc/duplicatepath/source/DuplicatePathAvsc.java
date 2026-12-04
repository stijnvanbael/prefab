package event.avsc.duplicatepath;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.AvscFile;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "duplicate-path", format = AvroFormat.class)
@Avsc(
        value = "event/avsc/simple/source/SimpleAvscEvent.avsc",
        files = @AvscFile(path = "event/avsc/simple/source/SimpleAvscEvent.avsc", keyProperty = "name")
)
public interface DuplicatePathAvsc {
}
