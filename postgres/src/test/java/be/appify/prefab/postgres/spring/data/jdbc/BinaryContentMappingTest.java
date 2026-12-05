package be.appify.prefab.postgres.spring.data.jdbc;

import be.appify.prefab.core.binary.BinaryContentToByteArrayConverter;
import be.appify.prefab.core.binary.ByteArrayToBinaryContentConverter;
import be.appify.prefab.core.domain.BinaryContent;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.core.TypeInformation;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.jdbc.core.convert.JdbcTypeFactory;
import org.springframework.data.jdbc.core.convert.RelationResolver;
import org.springframework.data.jdbc.core.mapping.JdbcMappingContext;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class BinaryContentMappingTest {
    private final JdbcCustomConversions conversions = new JdbcCustomConversions(
            List.of(new BinaryContentToByteArrayConverter(), new ByteArrayToBinaryContentConverter()));
    private final PrefabMappingJdbcConverter converter = new PrefabMappingJdbcConverter(
            new JdbcMappingContext(),
            mock(RelationResolver.class),
            conversions,
            mock(JdbcTypeFactory.class),
            JsonMapper.builder().build());

    @Test
    void binaryContentIsASimpleValueStoredAsBytes() {
        assertThat(conversions.isSimpleType(BinaryContent.class)).isTrue();
        assertThat(conversions.getCustomWriteTarget(BinaryContent.class)).contains(byte[].class);
    }

    @Test
    void storedBytesAreReadBackAsTheSameContent() {
        var content = BinaryContent.of(new byte[] {1, 2, 3});

        var stored = converter.writeValue(content, TypeInformation.of(byte[].class));
        var read = converter.readValue(stored, TypeInformation.of(BinaryContent.class));

        assertThat(stored).isEqualTo(new byte[] {1, 2, 3});
        assertThat(read).isEqualTo(content);
    }
}
