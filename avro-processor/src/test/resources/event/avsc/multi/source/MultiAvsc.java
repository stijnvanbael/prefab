package event.avsc.multi;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.AvscFile;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.Generate;
import be.appify.prefab.processor.assertion.AssertionPlugin;
import be.appify.prefab.processor.mother.MotherPlugin;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "multi-avsc", format = AvroFormat.class)
@Avsc(files = {
        @AvscFile(path = "event/avsc/multi/source/MultiAvscEventA.avsc", keyProperty = "id"),
        @AvscFile(path = "event/avsc/multi/source/MultiAvscEventB.avsc")
})
@Generate(plugin = MotherPlugin.class, enabled = false)
@Generate(plugin = AssertionPlugin.class, enabled = false)
public interface MultiAvsc {
}
