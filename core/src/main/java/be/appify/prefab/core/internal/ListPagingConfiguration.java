package be.appify.prefab.core.internal;

import be.appify.prefab.core.service.ListPaging;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Registers the {@link ListPaging} rules that generated list services apply.
 *
 * <p>The page size cap is {@code prefab.list.max-page-size}. It defaults to
 * {@code spring.data.web.pageable.max-page-size}, which is 2000 unless the application changed it, so the limit
 * REST clients meet today stays the same.</p>
 */
@AutoConfiguration
public class ListPagingConfiguration {

    /** Constructs a new ListPagingConfiguration. */
    public ListPagingConfiguration() {
    }

    /**
     * Registers the list paging rules.
     *
     * @param maxPageSize
     *         the largest page size a list operation returns
     * @return the rules
     */
    @Bean
    @ConditionalOnMissingBean
    public ListPaging listPaging(
            @Value("${prefab.list.max-page-size:${spring.data.web.pageable.max-page-size:2000}}") int maxPageSize
    ) {
        return new ListPaging(maxPageSize);
    }
}
