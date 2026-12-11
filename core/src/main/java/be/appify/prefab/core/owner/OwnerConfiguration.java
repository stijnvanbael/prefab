package be.appify.prefab.core.owner;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Registers a fallback {@link OwnerContextProvider} when the application has none.
 *
 * <p>The fallback resolves no owner, so owner-scoped records are invisible and cannot be created. This fails
 * closed on purpose: a missing provider must never expose another principal's records.</p>
 */
@AutoConfiguration(afterName = "be.appify.prefab.security.OwnerSecurityConfiguration")
@ConditionalOnBean(PrefabCoreConfiguration.class)
public class OwnerConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OwnerConfiguration.class);

    /** Constructs a new OwnerConfiguration. */
    public OwnerConfiguration() {
    }

    /**
     * Registers the fallback provider and logs a warning.
     *
     * @return a provider that never resolves an owner
     */
    @Bean
    @ConditionalOnMissingBean
    public OwnerContextProvider ownerContextProvider() {
        log.warn("No OwnerContextProvider bean found. Records of aggregates with an @Owner field are not visible. "
                + "Add prefab-security or implement OwnerContextProvider and register it as a Spring bean.");
        return Optional::empty;
    }
}
