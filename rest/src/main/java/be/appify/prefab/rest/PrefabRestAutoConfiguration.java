package be.appify.prefab.rest;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Import;

/**
 * Registers the optional REST frontend's validation and error mappings.
 */
@AutoConfiguration
@ConditionalOnBean(PrefabCoreConfiguration.class)
@Import({MultipartConstraintConfiguration.class, MultipartExceptionHandler.class,
        PrefabProblemExceptionHandler.class, PrefabOpenApiConfiguration.class})
public class PrefabRestAutoConfiguration {
}
