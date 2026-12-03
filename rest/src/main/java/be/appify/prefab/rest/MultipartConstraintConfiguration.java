package be.appify.prefab.rest;

import be.appify.prefab.core.annotations.validation.ContentType;
import be.appify.prefab.core.annotations.validation.FileSize;
import be.appify.prefab.core.annotations.validation.MultipartFileContentTypeValidator;
import be.appify.prefab.core.annotations.validation.MultipartFileSizeValidator;
import org.hibernate.validator.HibernateValidatorConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Adds multipart-specific validators to the core file constraints when the REST frontend is installed.
 */
@Configuration(proxyBeanMethods = false)
public class MultipartConstraintConfiguration {

    /**
     * Registers Spring multipart validators without coupling the core constraints to Spring MVC.
     */
    @Bean
    ValidationConfigurationCustomizer prefabMultipartConstraintCustomizer() {
        return configuration -> {
            if (configuration instanceof HibernateValidatorConfiguration hibernateConfiguration) {
                var mapping = hibernateConfiguration.createConstraintMapping();
                mapping.constraintDefinition(ContentType.class)
                        .includeExistingValidators(true)
                        .validatedBy(MultipartFileContentTypeValidator.class);
                mapping.constraintDefinition(FileSize.class)
                        .includeExistingValidators(true)
                        .validatedBy(MultipartFileSizeValidator.class);
                hibernateConfiguration.addMapping(mapping);
            } else {
                throw new IllegalStateException(
                        "Prefab REST multipart validation requires Hibernate Validator");
            }
        };
    }
}
