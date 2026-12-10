package be.appify.prefab.streams.engine;

import be.appify.prefab.core.domain.Keyed;
import be.appify.prefab.streams.tracing.TracingConfig;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InProcessPrefabStreamsShutdownTest {
    record Input(String key) implements Keyed<String> {}

    @Test
    void closeStopsRunningMaintenanceBeforeItReleasesTheSubscriptions() throws Exception {
        var maintenanceRunning = new CountDownLatch(1);
        var maintenanceFinished = new AtomicBoolean();
        var finishedBeforeSubscriptionClosed = new AtomicBoolean();
        var delegate = new InMemoryStreamStateRepository();
        var repository = (StreamStateRepository) Proxy.newProxyInstance(
                StreamStateRepository.class.getClassLoader(), new Class<?>[]{StreamStateRepository.class},
                (proxy, method, arguments) -> {
                    if (!method.getName().equals("activeMembers")) {
                        return invoke(delegate, method, arguments);
                    }
                    maintenanceRunning.countDown();
                    try {
                        TimeUnit.SECONDS.sleep(30);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        maintenanceFinished.set(true);
                    }
                    return invoke(delegate, method, arguments);
                });
        var inMemorySource = new InMemoryStreamSource();
        StreamSource source = (topic, handler) -> {
            var subscription = inMemorySource.subscribe(topic, handler);
            return () -> {
                finishedBeforeSubscriptionClosed.set(maintenanceFinished.get());
                subscription.close();
            };
        };
        var streams = new InProcessPrefabStreams(source, new InMemoryStreamSink(),
                repository, new InMemoryTopologyTestHarness.InMemoryTopicResolver("engine"),
                TracingConfig.disabled(), Duration.ofDays(1));
        streams.from(Input.class).end();
        var topology = streams.start();

        assertThat(maintenanceRunning.await(10, TimeUnit.SECONDS)).isTrue();
        topology.close();

        assertThat(maintenanceFinished).isTrue();
        assertThat(finishedBeforeSubscriptionClosed).isTrue();
    }

    private static Object invoke(Object target, Method method, Object[] arguments) throws Throwable {
        try {
            return method.invoke(target, arguments);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
