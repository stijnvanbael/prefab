package standalone.contract;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.annotations.Event;

@Event(topic = "receipts", format = AvroFormat.class)
public record ReceiptIssued(String id) {
}
