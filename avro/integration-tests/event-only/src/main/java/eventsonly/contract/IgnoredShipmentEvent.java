package eventsonly.contract;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.AvscFile;
import be.appify.prefab.core.annotations.Event;

@Event(topic = "ignored-shipments", format = AvroFormat.class, conformanceTest = false)
@Avsc(files = @AvscFile(path = "avro/ignored-shipment.avsc"))
public sealed interface IgnoredShipmentEvent permits IgnoredShipment {
}
