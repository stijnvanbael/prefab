package be.appify.prefab.core.sns;

import be.appify.prefab.core.diagnostics.FailureReport;
import be.appify.prefab.core.diagnostics.MissingBeanFailureAnalyzer;
import java.util.Map;

/** Explains missing SNS and SQS clients. */
class SnsBeanFailureAnalyzer extends MissingBeanFailureAnalyzer {

    private static final FailureReport SNS = new FailureReport(
            "Prefab needs an SNS client, but Spring Cloud AWS did not create it.",
            "Add spring-cloud-aws-starter-sns to the dependencies and set spring.cloud.aws.region.static "
                    + "and the credentials. Against LocalStack, also set spring.cloud.aws.sns.endpoint.");

    SnsBeanFailureAnalyzer() {
        super(Map.of(
                "io.awspring.cloud.sns.core.SnsTemplate", SNS,
                "software.amazon.awssdk.services.sns.SnsClient", SNS,
                "software.amazon.awssdk.services.sqs.SqsAsyncClient", new FailureReport(
                        "Prefab needs an SQS client, but Spring Cloud AWS did not create it.",
                        "Add spring-cloud-aws-starter-sqs to the dependencies and set spring.cloud.aws.region.static "
                                + "and the credentials. Against LocalStack, also set spring.cloud.aws.sqs.endpoint.")));
    }
}
