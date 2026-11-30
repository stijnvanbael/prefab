package com.example.shipping;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.annotations.Event;

@Event(topic = "shipments", format = AvroFormat.class)
@Avsc("avro/shipment-dispatched.avsc")
public sealed interface ShipmentEvent permits ShipmentDispatched {
}
