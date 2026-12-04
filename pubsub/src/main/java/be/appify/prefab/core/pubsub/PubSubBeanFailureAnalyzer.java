package be.appify.prefab.core.pubsub;

import be.appify.prefab.core.diagnostics.FailureReport;
import be.appify.prefab.core.diagnostics.MissingBeanFailureAnalyzer;
import java.util.Map;

/** Explains missing Google Cloud Pub/Sub beans. */
class PubSubBeanFailureAnalyzer extends MissingBeanFailureAnalyzer {

    private static final FailureReport PUB_SUB = new FailureReport(
            "Prefab needs a Google Cloud Pub/Sub bean, but Spring Cloud GCP did not create it.",
            "Check that spring.cloud.gcp.pubsub.enabled is not false, that spring.cloud.gcp.project-id is set and "
                    + "that credentials are available (spring.cloud.gcp.credentials.*). Against the emulator, set "
                    + "spring.cloud.gcp.pubsub.emulator-host.");

    PubSubBeanFailureAnalyzer() {
        super(Map.of(
                "com.google.cloud.spring.pubsub.PubSubAdmin", PUB_SUB,
                "com.google.cloud.spring.pubsub.core.PubSubTemplate", PUB_SUB,
                "com.google.cloud.spring.pubsub.core.subscriber.PubSubSubscriberTemplate", PUB_SUB));
    }
}
