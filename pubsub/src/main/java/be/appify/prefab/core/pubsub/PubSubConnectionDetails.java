package be.appify.prefab.core.pubsub;

import be.appify.prefab.core.api.PrefabApi;
import org.springframework.boot.autoconfigure.service.connection.ConnectionDetails;

/** Connection details for Pub/Sub services. */
@PrefabApi
public interface PubSubConnectionDetails extends ConnectionDetails {
    /**
     * Gets the emulator host for Pub/Sub.
     *
     * @return the emulator host
     */
    String getEmulatorHost();
}
