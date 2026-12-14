package be.appify.prefab.mongodb.spring;

import be.appify.prefab.core.binary.BinaryContentToByteArrayConverter;
import be.appify.prefab.core.binary.ByteArrayToBinaryContentConverter;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import be.appify.prefab.core.spring.data.FullTextLanguageSettings;
import be.appify.prefab.core.spring.data.FullTextQueryExecutor;
import be.appify.prefab.core.spring.data.RangeQueryExecutor;
import be.appify.prefab.mongodb.spring.data.mongodb.BsonBinaryToBinaryContentConverter;
import be.appify.prefab.mongodb.spring.data.mongodb.MongoFullTextQueryExecutor;
import be.appify.prefab.mongodb.spring.data.mongodb.MongoRangeQueryExecutor;
import be.appify.prefab.mongodb.spring.data.mongodb.PrefabMongoMappingContext;
import be.appify.prefab.mongodb.spring.data.mongodb.ReferenceToStringConverter;
import be.appify.prefab.mongodb.spring.data.mongodb.StringToReferenceConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.convert.DbRefResolver;
import org.springframework.data.mongodb.core.convert.DefaultDbRefResolver;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

/**
 * Spring auto-configuration for Prefab MongoDB persistence support.
 * <p>
 * Add {@code prefab-mongodb} as a Maven dependency to enable MongoDB-backed repositories. This configuration is
 * automatically applied via Spring Boot's auto-configuration mechanism and registers the converters needed to
 * store {@link be.appify.prefab.core.service.Reference} values as plain strings and the content of
 * {@link be.appify.prefab.core.domain.Binary} values as binary data in MongoDB documents.
 * </p>
 * <p>
 * It also replaces the default {@link MongoMappingContext} with {@link PrefabMongoMappingContext}, which adds
 * support for sealed interfaces annotated with {@link be.appify.prefab.core.annotations.Aggregate} as MongoDB
 * entity types (e.g. polymorphic aggregate roots).
 * </p>
 */
@AutoConfiguration(beforeName = "org.springframework.boot.data.mongodb.autoconfigure.DataMongoAutoConfiguration")
@ConditionalOnClass(MongoMappingContext.class)
@ConditionalOnBean(PrefabCoreConfiguration.class)
public class PrefabMongoConfiguration {

    /**
     * Constructs a new PrefabMongoConfiguration.
     */
    public PrefabMongoConfiguration() {
    }

    /**
     * Provides custom MongoDB type conversions that allow Prefab single-value types (such as
     * {@link be.appify.prefab.core.service.Reference}) to be stored as plain scalar values in MongoDB documents
     * rather than sub-documents.
     *
     * @return the custom MongoDB conversions
     */
    @Bean
    @ConditionalOnMissingBean
    public MongoCustomConversions mongoCustomConversions() {
        return MongoCustomConversions.create(adapter -> {
            adapter.registerConverter(new ReferenceToStringConverter());
            adapter.registerConverter(new StringToReferenceConverter());
            // The content of a Binary is stored as BSON binary data and read back into memory
            adapter.registerConverter(new BinaryContentToByteArrayConverter());
            adapter.registerConverter(new ByteArrayToBinaryContentConverter());
            adapter.registerConverter(new BsonBinaryToBinaryContentConverter());
        });
    }

    /**
     * Replaces the default {@link MongoMappingContext} with a Prefab-aware variant that recognises sealed
     * interfaces annotated with {@link be.appify.prefab.core.annotations.Aggregate} as valid MongoDB entity
     * types, enabling polymorphic aggregate repositories backed by a single MongoDB collection.
     *
     * @return the Prefab-customised MongoDB mapping context
     */
    @Bean
    @ConditionalOnMissingBean
    public MongoMappingContext mongoMappingContext() {
        return new PrefabMongoMappingContext();
    }

    /**
     * Provides a {@link MappingMongoConverter} that registers {@link java.time.Instant} and other
     * {@code java.time} types as simple types, preventing Spring Data from attempting to reflectively
     * construct them via private constructors (which fails under the Java module system).
     *
     * @param mongoDatabaseFactory
     *         the factory used to resolve database references
     * @param conversions
     *         the custom conversions to apply, including Prefab converters
     * @param mappingContext
     *         the mapping context used to map entities to MongoDB documents
     * @return the configured {@link MappingMongoConverter}
     */
    @Bean
    @ConditionalOnMissingBean
    public MappingMongoConverter mappingMongoConverter(
            MongoDatabaseFactory mongoDatabaseFactory,
            MongoCustomConversions conversions,
            MongoMappingContext mappingContext
    ) {
        var dbRefResolver = new DefaultDbRefResolver(mongoDatabaseFactory);
        var converter = new MappingMongoConverter(dbRefResolver, mappingContext);
        converter.setCustomConversions(conversions);
        mappingContext.setSimpleTypeHolder(conversions.getSimpleTypeHolder());
        mappingContext.afterPropertiesSet();
        converter.afterPropertiesSet();
        return converter;
    }

    /**
     * Provides the {@link RangeQueryExecutor} used by generated services for range filters.
     *
     * @param operations
     *         provider of the MongoDB operations
     * @return the range query executor
     */
    @Bean
    @ConditionalOnMissingBean
    public RangeQueryExecutor rangeQueryExecutor(ObjectProvider<MongoOperations> operations) {
        return new MongoRangeQueryExecutor(operations);
    }

    /**
     * Provides the {@link FullTextQueryExecutor} used by generated services for full-text filters.
     *
     * @param operations
     *         provider of the MongoDB operations
     * @param context
     *         the application context, which holds the {@code prefab.full-text.language} property and the language of
     *         the generated indexes
     * @return the full-text query executor
     */
    @Bean
    @ConditionalOnMissingBean
    public FullTextQueryExecutor fullTextQueryExecutor(
            ObjectProvider<MongoOperations> operations,
            ApplicationContext context
    ) {
        var settings = FullTextLanguageSettings.of(context.getEnvironment(), context.getClassLoader());
        return new MongoFullTextQueryExecutor(operations, settings.language());
    }
}
