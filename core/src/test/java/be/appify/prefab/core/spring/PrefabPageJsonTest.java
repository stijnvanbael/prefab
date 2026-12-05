package be.appify.prefab.core.spring;

import be.appify.prefab.core.spring.PrefabPage.PageMetadata;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pins the JSON of a generated list endpoint, which the compatibility policy lists as part of the HTTP contract. Only
 * {@code content} and {@code page} are the contract: the other properties come from the Spring Data {@code Page}
 * interface and may change with Spring Data.
 */
class PrefabPageJsonTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void writesContentAndPageInformation() {
        var page = new PrefabPage<>(List.of("a", "b"), new PageMetadata(2, 0, 5, 3));

        var json = mapper.readTree(mapper.writeValueAsString(page));

        assertThat(json.get("content")).isEqualTo(mapper.readTree("[\"a\",\"b\"]"));
        assertThat(json.get("page")).isEqualTo(
                mapper.readTree("{\"size\":2,\"number\":0,\"totalElements\":5,\"totalPages\":3}"));
    }
}
