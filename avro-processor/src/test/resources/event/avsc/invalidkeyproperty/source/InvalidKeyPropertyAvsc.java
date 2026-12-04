package event.avsc.invalidkeyproperty;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.AvscFile;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "invalid-key-property", format = AvroFormat.class)
@Avsc(files = @AvscFile(path = "event/avsc/simple/source/SimpleAvscEvent.avsc", keyProperty = "missing"))
public interface InvalidKeyPropertyAvsc {
}
