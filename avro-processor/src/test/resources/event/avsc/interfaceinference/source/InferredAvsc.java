package event.avsc.interfaceinference;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.AvscInterface;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "inferred", format = AvroFormat.class)
@Avsc({"event/avsc/interfaceinference/source/started.avsc", "event/avsc/interfaceinference/source/stopped.avsc"})
@AvscInterface(type = Marker.class, name = "started")
@AvscInterface(type = Marker.class, name = "stopped")
@AvscInterface(type = Marker.class, name = "startDetail")
@AvscInterface(type = Marker.class, name = "stopReason")
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
public interface InferredAvsc {
}

interface Marker {
}
