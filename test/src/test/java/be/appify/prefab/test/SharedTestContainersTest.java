package be.appify.prefab.test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.github.dockerjava.api.command.CreateContainerCmd;
import org.mockito.ArgumentCaptor;
import org.testcontainers.containers.GenericContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SharedTestContainersTest {

    private final String name = "shared-" + UUID.randomUUID();
    private final AtomicInteger removals = new AtomicInteger();

    @Test
    @DisplayName("getOrStart_givenRunningContainerWithSameName_returnsSameContainerWithoutCreatingAnother")
    @SuppressWarnings("rawtypes")
    void getOrStart_givenRunningContainerWithSameName_returnsSameContainerWithoutCreatingAnother() {
        var container = runningContainer();
        var created = new AtomicInteger();

        var first = SharedTestContainers.getOrStart(name, removals::incrementAndGet, () -> {
            created.incrementAndGet();
            return container;
        });
        var second = SharedTestContainers.getOrStart(name, removals::incrementAndGet, () -> {
            created.incrementAndGet();
            return runningContainer();
        });

        assertThat(second).isSameAs(first).isSameAs(container);
        assertThat(created).hasValue(1);
        assertThat(removals).hasValue(1);
        verify(container).start();
    }

    @Test
    @DisplayName("getOrStart_givenRunningContainer_doesNotRemoveStaleContainers")
    void getOrStart_givenRunningContainer_doesNotRemoveStaleContainers() {
        SharedTestContainers.getOrStart(name, removals::incrementAndGet, SharedTestContainersTest::runningContainer);
        var removalsBeforeSecondCall = removals.get();

        SharedTestContainers.getOrStart(name, removals::incrementAndGet, SharedTestContainersTest::runningContainer);

        assertThat(removals).hasValue(removalsBeforeSecondCall);
    }

    @Test
    @DisplayName("getOrStart_givenStoppedContainer_startsNewContainer")
    void getOrStart_givenStoppedContainer_startsNewContainer() {
        var stopped = runningContainer();
        SharedTestContainers.getOrStart(name, removals::incrementAndGet, () -> stopped);
        when(stopped.isRunning()).thenReturn(false);
        var replacement = runningContainer();

        var result = SharedTestContainers.getOrStart(name, removals::incrementAndGet, () -> replacement);

        assertThat(result).isSameAs(replacement);
        assertThat(removals).hasValue(2);
        verify(replacement).start();
    }

    @Test
    @DisplayName("getOrStart_givenDifferentNames_createsSeparateContainers")
    void getOrStart_givenDifferentNames_createsSeparateContainers() {
        var first = SharedTestContainers.getOrStart(name, removals::incrementAndGet,
                SharedTestContainersTest::runningContainer);
        var second = SharedTestContainers.getOrStart(name + "-other", removals::incrementAndGet,
                SharedTestContainersTest::runningContainer);

        assertThat(second).isNotSameAs(first);
    }

    @Test
    @DisplayName("getOrStart_givenSecondCall_neverStopsSharedContainer")
    void getOrStart_givenSecondCall_neverStopsSharedContainer() {
        var container = SharedTestContainers.getOrStart(name, removals::incrementAndGet,
                SharedTestContainersTest::runningContainer);

        SharedTestContainers.getOrStart(name, removals::incrementAndGet, SharedTestContainersTest::runningContainer);

        verify(container, never()).stop();
    }

    @Test
    @DisplayName("named_givenDifferentNames_labelsEachContainerWithItsOwnName")
    @SuppressWarnings("rawtypes")
    void named_givenDifferentNames_labelsEachContainerWithItsOwnName() {
        var first = mock(GenericContainer.class);
        var second = mock(GenericContainer.class);

        SharedTestContainers.named(first, "slot_1");
        SharedTestContainers.named(second, "slot_2");

        verify(first).withLabel(SharedTestContainers.CONTAINER_NAME_LABEL, "slot_1");
        verify(second).withLabel(SharedTestContainers.CONTAINER_NAME_LABEL, "slot_2");
        verify(first, never()).withLabel(SharedTestContainers.CONTAINER_NAME_LABEL, "slot_2");
    }

    @Test
    @DisplayName("named_givenName_appliesItAsDockerName")
    @SuppressWarnings({"rawtypes", "unchecked"})
    void named_givenName_appliesItAsDockerName() {
        var container = mock(GenericContainer.class);
        var modifier = ArgumentCaptor.forClass(Consumer.class);

        SharedTestContainers.named(container, "slot_1");
        verify(container).withCreateContainerCmdModifier(modifier.capture());
        var command = mock(CreateContainerCmd.class);
        modifier.getValue().accept(command);

        verify(command).withName("slot_1");
    }

    @Test
    @DisplayName("getOrStart_givenContainer_namesItAfterTheRegistryKey")
    @SuppressWarnings("rawtypes")
    void getOrStart_givenContainer_namesItAfterTheRegistryKey() {
        var container = SharedTestContainers.getOrStart(name, removals::incrementAndGet,
                SharedTestContainersTest::runningContainer);

        verify(container).withLabel(SharedTestContainers.CONTAINER_NAME_LABEL, name);
    }

    @SuppressWarnings("rawtypes")
    private static GenericContainer runningContainer() {
        var container = mock(GenericContainer.class);
        when(container.isRunning()).thenReturn(true);
        return container;
    }
}
