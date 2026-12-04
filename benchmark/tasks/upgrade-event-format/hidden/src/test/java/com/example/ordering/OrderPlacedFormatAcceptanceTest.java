package com.example.ordering;

import be.appify.prefab.core.annotations.Event;
import be.appify.prefab.core.format.JsonFormat;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OrderPlacedFormatAcceptanceTest {
    @Test
    void theEventUsesExplicitJsonWithoutTheRemovedSetting() throws Exception {
        var source = Files.readString(Path.of("src/main/java/com/example/ordering/OrderPlaced.java"));

        assertThat(source).doesNotContain("serialization").doesNotContain("Serialization");
        assertThat(OrderPlaced.class.getAnnotation(Event.class).format()).isEqualTo(JsonFormat.class);
    }
}
