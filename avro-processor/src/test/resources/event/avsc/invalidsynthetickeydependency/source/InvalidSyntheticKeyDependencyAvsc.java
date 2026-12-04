package event.avsc.invalidsynthetickeydependency;

import be.appify.prefab.core.annotations.Avsc;
import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.annotations.PartitioningKey;
import be.appify.prefab.avro.format.AvroFormat;

@Event(topic = "invalid-synthetic-key-dependency", format = AvroFormat.class)
@Avsc({
        "event/avsc/invalidsynthetickeydependency/source/InvalidSyntheticKeyDependencyEventA.avsc",
        "event/avsc/invalidsynthetickeydependency/source/InvalidSyntheticKeyDependencyEventB.avsc"
})
public interface InvalidSyntheticKeyDependencyAvsc {
    String tenantId();

    String orderId();

    @PartitioningKey
    default String tenantOrderKey() {
        return tenantId() + ":" + orderId();
    }
}
