package be.appify.prefab.rest;

import io.github.wimdeblauwe.errorhandlingspringbootstarter.FallbackApiExceptionHandler;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.mapper.ErrorCodeMapper;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.mapper.ErrorMessageMapper;
import io.github.wimdeblauwe.errorhandlingspringbootstarter.mapper.HttpStatusMapper;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;

/**
 * Replaces the fallback of the error handling starter, which returns the message of any exception that no handler
 * claims, with {@link PrefabFallbackApiExceptionHandler}.
 *
 * <p>It runs before the starter's own configuration, whose fallback backs off for an existing
 * {@link FallbackApiExceptionHandler} bean. An application that defines its own fallback keeps it.</p>
 */
@AutoConfiguration(beforeName = "io.github.wimdeblauwe.errorhandlingspringbootstarter.servlet.ServletErrorHandlingConfiguration")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "error.handling", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PrefabErrorFallbackConfiguration {

    PrefabErrorFallbackConfiguration() {
    }

    /**
     * Creates the fallback that keeps exception messages out of error bodies.
     *
     * @param statusMapper  the starter's mapping from an exception to an HTTP status
     * @param codeMapper    the starter's mapping from an exception to an error code
     * @param messageMapper the starter's mapping from an exception to a configured message
     * @return the fallback handler
     */
    @Bean
    @ConditionalOnMissingBean(FallbackApiExceptionHandler.class)
    FallbackApiExceptionHandler prefabFallbackApiExceptionHandler(
            HttpStatusMapper statusMapper,
            ErrorCodeMapper codeMapper,
            ErrorMessageMapper messageMapper
    ) {
        return new PrefabFallbackApiExceptionHandler(statusMapper, codeMapper, messageMapper);
    }
}
