package be.appify.prefab.test.conformance;

import be.appify.prefab.avro.format.AvroFormat;
import be.appify.prefab.avro.format.AvroFormatCustomizer;
import be.appify.prefab.core.api.GeneratedCodeSupport;
import be.appify.prefab.core.messaging.EventRegistry;
import java.util.HashSet;
import java.util.Set;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.convert.support.DefaultConversionService;

/**
 * Assembles the generated Avro components needed for a standalone format check without starting an application.
 */
@GeneratedCodeSupport
public final class AvroConformanceFixture {
    private AvroConformanceFixture() {
    }

    /**
     * Creates an Avro format with the given generated converters and schema registrars.
     *
     * @param components generated components required by the event
     * @return a format with those components applied
     */
    public static AvroFormat create(Class<?>... components) {
        var factory = new DefaultListableBeanFactory();
        var registered = new HashSet<Class<?>>();
        for (var component : components) {
            register(factory, registered, component);
        }
        var conversions = new DefaultConversionService();
        for (var name : factory.getBeanNamesForType(Converter.class)) {
            if (factory.getBean(name) instanceof Converter<?, ?> converter) {
                conversions.addConverter(converter);
            }
        }
        var format = new AvroFormat(conversions, new EventRegistry());
        factory.getBeansOfType(AvroFormatCustomizer.class).values()
                .forEach(customizer -> customizer.customize(format));
        return format;
    }

    private static void register(DefaultListableBeanFactory factory, Set<Class<?>> registered, Class<?> component) {
        if (!registered.add(component)) {
            return;
        }
        var constructors = component.getConstructors();
        if (constructors.length != 1) {
            throw new IllegalArgumentException("Expected one public constructor on generated Avro component "
                    + component.getName());
        }
        for (var dependency : constructors[0].getParameterTypes()) {
            register(factory, registered, dependency);
        }
        var definition = new RootBeanDefinition(component);
        definition.setAutowireMode(AbstractBeanDefinition.AUTOWIRE_CONSTRUCTOR);
        factory.registerBeanDefinition(component.getName(), definition);
    }
}
