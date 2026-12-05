package be.appify.prefab.core.domain;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BinaryJsonTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void writesNameContentTypeAndSizeButNoContent() {
        var json = mapper.writeValueAsString(Binary.of("grinder.png", "image/png", new byte[] {1, 2, 3}));

        assertThat(json).isEqualTo("{\"name\":\"grinder.png\",\"contentType\":\"image/png\",\"size\":3}");
    }

    @Test
    void readsABinaryThatKnowsItsSizeButNotItsContent() {
        var binary = mapper.readValue("{\"name\":\"grinder.png\",\"contentType\":\"image/png\",\"size\":3}",
                Binary.class);

        assertThat(binary.name()).isEqualTo("grinder.png");
        assertThat(binary.contentType()).isEqualTo("image/png");
        assertThat(binary.size()).isEqualTo(3);
        assertThat(binary).isEqualTo(mapper.readValue(mapper.writeValueAsString(binary), Binary.class));
        assertThatThrownBy(binary::openStream)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("@Download");
    }

    @Test
    void contentReadFromJsonNeverEqualsLoadedContent() {
        var read = mapper.readValue("{\"name\":\"a\",\"contentType\":\"text/plain\",\"size\":1}", Binary.class);

        assertThat(read.data()).isNotEqualTo(BinaryContent.of(new byte[] {1}));
        assertThat(BinaryContent.of(new byte[] {1})).isNotEqualTo(read.data());
    }
}
