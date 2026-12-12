package be.appify.prefab.core.messaging;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.util.unit.DataSize;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PayloadLimitTest {

    @Test
    void acceptsAPayloadAtTheLimit() {
        var limit = new PayloadLimit(4);

        assertThatCode(() -> limit.check(new byte[4])).doesNotThrowAnyException();
        assertThatCode(() -> limit.check("abcd")).doesNotThrowAnyException();
    }

    @Test
    void rejectsAPayloadAboveTheLimitWithItsSizeButNotItsContent() {
        var limit = new PayloadLimit(4);

        assertThatThrownBy(() -> limit.check("secret"))
                .isInstanceOfSatisfying(PayloadTooLargeException.class, e -> {
                    assertThat(e.size()).isEqualTo(6);
                    assertThat(e.limit()).isEqualTo(4);
                    assertThat(e.getMessage()).isEqualTo("Message payload of 6 bytes exceeds the limit of 4 bytes")
                            .doesNotContain("secret");
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"é", "€", "😀"})
    void countsTheUtf8BytesOfAText(String character) {
        var bytes = character.getBytes(StandardCharsets.UTF_8).length;

        assertThatCode(() -> new PayloadLimit(bytes).check(character)).doesNotThrowAnyException();
        assertThatThrownBy(() -> new PayloadLimit(bytes - 1).check(character))
                .isInstanceOf(PayloadTooLargeException.class);
    }

    @Test
    void rejectsALimitThatIsNotPositive() {
        assertThatThrownBy(() -> new PayloadLimit(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void readsTheLimitFromAProperty() {
        var environment = new MockEnvironment().withProperty("prefab.kafka.max-payload-size", "512KB");

        var limit = PayloadLimit.configured(environment, "prefab.kafka.max-payload-size", DataSize.ofMegabytes(1));

        assertThat(limit.maxBytes()).isEqualTo(512 * 1024);
    }

    @Test
    void fallsBackToTheDefaultWithoutAProperty() {
        var limit = PayloadLimit.configured(new MockEnvironment(), "prefab.kafka.max-payload-size",
                DataSize.ofMegabytes(1));

        assertThat(limit.maxBytes()).isEqualTo(1024 * 1024);
    }

    @Test
    void failsOnAPropertyThatIsNotPositive() {
        var environment = new MockEnvironment().withProperty("prefab.kafka.max-payload-size", "0B");

        assertThatThrownBy(() -> PayloadLimit.configured(environment, "prefab.kafka.max-payload-size",
                DataSize.ofMegabytes(1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("prefab.kafka.max-payload-size must be positive");
    }
}
