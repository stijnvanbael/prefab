package be.appify.prefab.rest;

import be.appify.prefab.core.annotations.Doc;
import be.appify.prefab.core.annotations.Example;
import java.util.Arrays;
import org.springdoc.core.customizers.PropertyCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Applies Prefab documentation annotations to REST schemas. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(PropertyCustomizer.class)
class PrefabOpenApiConfiguration {
    @Bean
    PropertyCustomizer prefabPropertyCustomizer() {
        return (schema, type) -> {
            if (schema == null || type.getCtxAnnotations() == null) {
                return schema;
            }
            Arrays.stream(type.getCtxAnnotations()).forEach(annotation -> {
                if (annotation instanceof Doc doc && schema.getDescription() == null) {
                    schema.setDescription(doc.value());
                } else if (annotation instanceof Example example && !schema.getExampleSetFlag()) {
                    schema.setExample(example.value());
                }
            });
            return schema;
        };
    }
}
