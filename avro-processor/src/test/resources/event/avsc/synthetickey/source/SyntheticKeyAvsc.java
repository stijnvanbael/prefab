package event.avsc.synthetic;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.PartitioningKey;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "synthetic-key", format = AvroFormat.class)
@Avsc("event/avsc/synthetickey/source/SyntheticKeyAvscEvent.avsc")
public interface SyntheticKeyAvsc {
    String tenantId();

    String orderId();

    @PartitioningKey
    default String tenantOrderKey() {
        return tenantId() + ":" + orderId();
    }
}
