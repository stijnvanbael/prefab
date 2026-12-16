package be.appify.prefab.avro.processor;

import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.avro.Schema;

/** Collects the named types (records, enums, including nested ones) of an Avro schema by full name. */
final class AvscNamedTypes {

    private AvscNamedTypes() {
    }

    /**
     * Collects {@code schema} and every record or enum reachable from it.
     *
     * @param schema the root schema
     * @return the named types by their full Avro name, in encounter order
     */
    static Map<String, Schema> of(Schema schema) {
        var collected = new LinkedHashMap<String, Schema>();
        collectInto(schema, collected);
        return collected;
    }

    static void collectInto(Schema schema, Map<String, Schema> collected) {
        if (schema == null) return;
        switch (schema.getType()) {
            case RECORD -> {
                if (collected.containsKey(schema.getFullName())) return;
                collected.put(schema.getFullName(), schema);
                schema.getFields().forEach(field -> collectInto(field.schema(), collected));
            }
            case ENUM -> collected.putIfAbsent(schema.getFullName(), schema);
            case ARRAY -> collectInto(schema.getElementType(), collected);
            case UNION -> schema.getTypes().forEach(type -> collectInto(type, collected));
            default -> { /* primitives and logical types need no traversal */ }
        }
    }
}
