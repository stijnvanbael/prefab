package be.appify.prefab.core.internal;

import be.appify.prefab.core.service.InputLimits;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Registers the {@link InputLimits} that generated list and autocomplete services apply.
 *
 * <p>The maximum length of search and filter text is {@code prefab.input.max-search-length}, 256 characters by
 * default: far more than a person types into a search box or a filter field.</p>
 */
@AutoConfiguration
public class InputLimitsConfiguration {

    /** Constructs a new InputLimitsConfiguration. */
    public InputLimitsConfiguration() {
    }

    /**
     * Registers the input limits.
     *
     * @param maxSearchLength
     *         the largest number of characters of a search or filter text
     * @return the limits
     */
    @Bean
    @ConditionalOnMissingBean
    public InputLimits inputLimits(@Value("${prefab.input.max-search-length:256}") int maxSearchLength) {
        return new InputLimits(maxSearchLength);
    }
}
