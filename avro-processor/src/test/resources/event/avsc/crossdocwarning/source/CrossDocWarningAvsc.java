package event.avsc.crossdocwarning;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "cross-doc-warning", format = AvroFormat.class)
@Avsc({
    "event/avsc/crossdocwarning/source/CrossEventC.avsc",
    "event/avsc/crossdocwarning/source/CrossEventD.avsc"
})
public interface CrossDocWarningAvsc {
}

