package event.avsc.crossincompatible;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "cross-incompatible", format = AvroFormat.class)
@Avsc({
    "event/avsc/crossincompatible/source/CrossEventA.avsc",
    "event/avsc/crossincompatible/source/CrossEventB.avsc"
})
public interface CrossIncompatibleAvsc {
}

