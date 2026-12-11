package be.appify.prefab.core.internal;

import be.appify.prefab.core.service.ListPaging;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

class ListPagingConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ListPagingConfiguration.class));

    @Test
    void capsAtTheSpringDataWebDefaultWhenNothingIsConfigured() {
        runner.run(context -> assertThat(maxPageSizeOf(context.getBean(ListPaging.class))).isEqualTo(2000));
    }

    @Test
    void followsTheSpringDataWebMaximumWhenTheApplicationChangedIt() {
        runner.withPropertyValues("spring.data.web.pageable.max-page-size=50")
                .run(context -> assertThat(maxPageSizeOf(context.getBean(ListPaging.class))).isEqualTo(50));
    }

    @Test
    void prefabPropertyTakesPrecedence() {
        runner.withPropertyValues("spring.data.web.pageable.max-page-size=50", "prefab.list.max-page-size=10")
                .run(context -> assertThat(maxPageSizeOf(context.getBean(ListPaging.class))).isEqualTo(10));
    }

    private static int maxPageSizeOf(ListPaging paging) {
        return paging.resolve(PageRequest.of(0, Integer.MAX_VALUE), Sort.unsorted(), Set.of()).getPageSize();
    }
}
