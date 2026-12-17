package be.appify.prefab.example.showcase.support;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.core.format.SerializationFormat.Encoded;
import be.appify.prefab.core.format.SerializationFormat.EncodeContext;
import be.appify.prefab.core.format.Wire;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.example.showcase.payment.PaymentEvent;
import java.util.ArrayList;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.springframework.core.convert.ConversionService;

/**
 * Messages that an older version of the payment service published.
 *
 * <p>The older version of {@code PaymentEvent.Refunded} also carried a {@code reason} that has since been removed. A
 * consumer that only knows the current schema can read such a message once it knows the schema it was written with.
 */
public final class OlderPaymentEvents {
    /** The topic of the payment events. */
    public static final String TOPIC = "showcase.payment";

    private OlderPaymentEvents() {
    }

    /**
     * Encodes a refund the way the older version wrote it, and registers the older writer schema with the consumer.
     *
     * @param avro       the format of the application that consumes the message
     * @param conversion converts the current event to its record
     * @param wire       the transport the message is published on
     * @param paymentId  the refunded payment
     * @return the payload and the format metadata that the transport has to carry
     */
    public static Encoded refunded(AvroFormat avro, ConversionService conversion, Wire wire, String paymentId) {
        var current = conversion.convert(new PaymentEvent.Refunded(Reference.fromId(paymentId)), GenericRecord.class);
        var older = olderSchema(current.getSchema());
        avro.registerWriterSchema(older);
        var record = new GenericData.Record(older);
        record.put("payment", current.get("payment"));
        record.put("reason", "customer changed their mind");
        return avro.encode(new EncodeContext(TOPIC, record, wire));
    }

    private static Schema olderSchema(Schema current) {
        var fields = new ArrayList<Schema.Field>();
        current.getFields().forEach(field -> fields.add(new Schema.Field(field, field.schema())));
        fields.add(new Schema.Field("reason", Schema.create(Schema.Type.STRING)));
        return Schema.createRecord(current.getName(), null, current.getNamespace(), false, fields);
    }
}
