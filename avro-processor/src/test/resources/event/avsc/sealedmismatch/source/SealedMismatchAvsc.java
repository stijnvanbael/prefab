package event.avsc.sealedmismatch;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "sealed-mismatch-avsc", format = AvroFormat.class)
@Avsc("event/avsc/sealedmismatch/source/OrderUpdated.avsc")
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
public sealed interface SealedMismatchAvsc permits OrderUpdated {
}
