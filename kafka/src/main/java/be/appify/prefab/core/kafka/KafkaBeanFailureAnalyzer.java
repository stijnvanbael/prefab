package be.appify.prefab.core.kafka;

import be.appify.prefab.core.diagnostics.FailureReport;
import be.appify.prefab.core.diagnostics.MissingBeanFailureAnalyzer;
import java.util.Map;

/** Explains missing Kafka beans. */
class KafkaBeanFailureAnalyzer extends MissingBeanFailureAnalyzer {

    KafkaBeanFailureAnalyzer() {
        super(Map.of(
                "org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails", new FailureReport(
                        "Prefab needs Kafka connection details, but Spring Boot did not create them.",
                        "Add spring-boot-starter-kafka to the dependencies, and make sure Kafka auto-configuration "
                                + "is not excluded. Set spring.kafka.bootstrap-servers to your brokers.")));
    }
}
