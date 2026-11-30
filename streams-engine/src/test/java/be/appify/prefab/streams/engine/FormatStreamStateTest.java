package be.appify.prefab.streams.engine;

import be.appify.prefab.core.format.JsonFormat;
import be.appify.prefab.core.format.SerializationFormats;
import be.appify.prefab.streams.testformat.Reading;
import be.appify.prefab.streams.testformat.Tally;
import be.appify.prefab.streams.testformat.TextRecordFormat;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** {@code @StreamState(format = ...)} on the stores of the database-backed repositories. */
class FormatStreamStateTest {
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final SerializationFormats formats =
            SerializationFormats.of(new JsonFormat(mapper), new TextRecordFormat());
    private final JsonStreamStateCodec codec = new JsonStreamStateCodec(formats);

    @Test
    void storesAStateTypeInTheFormatItSelects() {
        var stored = codec.encodeValue(new Tally("a", 3));

        var envelope = mapper.readTree(stored);
        assertThat(envelope.get("type").asString()).isEqualTo(Tally.class.getName());
        assertThat(envelope.get("format").asString()).isEqualTo(TextRecordFormat.class.getName());
        assertThat(java.util.Base64.getDecoder().decode(envelope.get("payload").asString()))
                .isEqualTo("id=a\nreadings=3\n".getBytes(StandardCharsets.UTF_8));
        assertThat(codec.decodeValue(stored)).isEqualTo(new Tally("a", 3));
    }

    @Test
    void keepsJsonForStateWithoutTheAnnotationEvenWhenTheTypeIsAnEventInAnotherFormat() {
        var stored = codec.encodeValue(new Reading("a", 21));

        var envelope = mapper.readTree(stored);
        assertThat(envelope.get("encoding").asString()).isEqualTo("nested-types-v1");
        assertThat(envelope.has("format")).isFalse();
        assertThat(codec.decodeValue(stored)).isEqualTo(new Reading("a", 21));
    }

    @Test
    void keepsJsonForNonRecordStateAndNullValues() {
        assertThat(codec.decodeValue(codec.encodeValue(Map.of("count", 2)))).isEqualTo(Map.of("count", 2));
        assertThat(codec.decodeValue(codec.encodeValue(null))).isNull();
    }

    @Test
    void readsAValueWithTheFormatItWasWrittenWith() {
        var stored = codec.encodeValue(new Tally("a", 3));

        assertThat(new JsonStreamStateCodec(formats).decodeValue(stored)).isEqualTo(new Tally("a", 3));
    }

    @Test
    void writesJsonWhenTheCodecHasNoFormatsAndRefusesToReadAFormattedValue() {
        var plain = new JsonStreamStateCodec();

        assertThat(mapper.readTree(plain.encodeValue(new Tally("a", 3))).get("encoding").asString())
                .isEqualTo("nested-types-v1");
        assertThatThrownBy(() -> plain.decodeValue(codec.encodeValue(new Tally("a", 3))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(Tally.class.getName());
    }

    @Test
    void outboxMessagesStayJsonWhateverTheFormatOfTheirValues() {
        var message = new StreamMessage("m-1", "a", new Tally("a", 3), Map.of(), Instant.parse("2026-01-01T00:00:00Z"));

        var decoded = codec.decodeMessage(codec.encodeMessage(message));

        assertThat(decoded.value()).isEqualTo(new Tally("a", 3));
        assertThat(new String(codec.encodeMessage(message), StandardCharsets.UTF_8)).contains("\"readings\":3");
    }
}
