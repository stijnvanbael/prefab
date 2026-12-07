package eventsonly.contract;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.AvscFile;
import be.appify.prefab.core.annotations.Event;

@Event(topic = "shipments", format = AvroFormat.class)
@Avsc(files = @AvscFile(path = "avro/shipment-dispatched.avsc"))
public sealed interface ShipmentEvent permits ShipmentDispatched {
}
