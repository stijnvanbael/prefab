package be.appify.prefab.core.format;

import be.appify.prefab.core.format.SerializationFormat.DecodeContext;
import be.appify.prefab.core.format.SerializationFormat.Target;
import be.appify.prefab.core.versioning.EventMigrator;
import be.appify.prefab.core.versioning.MessageVersions;
import tools.jackson.databind.json.JsonMapper;

/**
 * The part of decoding that every transport shares: read the payload with its format, then either bind it or, when
 * the message was written with an older version of the event contract, migrate its tree.
 */
public final class FormatDecoding {
    private FormatDecoding() {
    }

    /**
     * Decodes a payload, applying event migrations when the message version requires them.
     *
     * @param format   the format of the topic
     * @param context  the payload and what the transport knows about it
     * @param migrator the event migrator
     * @param versions the version headers of the message
     * @param mapper   the mapper that binds migrated trees to snapshot types
     * @return the event
     */
    public static Object decode(
            SerializationFormat format,
            DecodeContext context,
            EventMigrator migrator,
            MessageVersions versions,
            JsonMapper mapper
    ) {
        var payload = format.read(context);
        var plan = switch (payload.target()) {
            case Target.ForClass forClass -> migrator.plan(forClass.type(), versions);
            case Target.ForBinding forBinding -> migrator.plan(forBinding.binding(), versions);
        };
        return plan.isRequired() ? plan.apply(payload.tree(), mapper) : payload.value();
    }
}
