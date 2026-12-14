package be.appify.prefab.postgres.spring;

import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import be.appify.prefab.core.spring.data.jdbc.DbColumnConverterContributor;
import be.appify.prefab.core.spring.data.FullTextLanguageSettings;
import be.appify.prefab.core.spring.data.FullTextQueryExecutor;
import be.appify.prefab.core.spring.data.RangeQueryExecutor;
import be.appify.prefab.core.util.FullTextLanguages;
import be.appify.prefab.core.spring.data.jdbc.PolymorphicReadingConverter;
import be.appify.prefab.core.binary.BinaryContentToByteArrayConverter;
import be.appify.prefab.core.binary.ByteArrayToBinaryContentConverter;
import be.appify.prefab.postgres.spring.data.jdbc.JdbcFullTextQueryExecutor;
import be.appify.prefab.postgres.spring.data.jdbc.JdbcRangeQueryExecutor;
import be.appify.prefab.postgres.spring.data.jdbc.PrefabDataAccessStrategy;
import be.appify.prefab.postgres.spring.data.jdbc.PrefabJdbcAggregateTemplate;
import be.appify.prefab.postgres.spring.data.jdbc.PrefabJdbcDialect;
import be.appify.prefab.postgres.spring.data.jdbc.PrefabJdbcMappingContext;
import be.appify.prefab.postgres.spring.data.jdbc.PrefabMappingJdbcConverter;
import be.appify.prefab.postgres.spring.data.jdbc.PrefabNamingStrategy;
import be.appify.prefab.postgres.spring.data.jdbc.SingleValueRecordSimpleTypeHolder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.jdbc.core.JdbcAggregateOperations;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.data.jdbc.core.convert.DataAccessStrategy;
import org.springframework.data.jdbc.core.convert.DefaultJdbcTypeFactory;
import org.springframework.data.jdbc.core.convert.JdbcConverter;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.jdbc.core.convert.RelationResolver;
import org.springframework.data.jdbc.core.dialect.JdbcDialect;
import org.springframework.data.jdbc.core.mapping.JdbcMappingContext;
import org.springframework.data.jdbc.repository.config.AbstractJdbcConfiguration;
import org.springframework.data.relational.RelationalManagedTypes;
import org.springframework.data.relational.core.mapping.NamingStrategy;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcOperations;
import tools.jackson.databind.json.JsonMapper;

/**
 * Spring auto-configuration for Prefab PostgreSQL/JDBC persistence support.
 * <p>
 * Add {@code prefab-postgres} as a Maven dependency to enable PostgreSQL-backed repositories. This configuration is
 * automatically applied via Spring Boot's auto-configuration mechanism.
 * </p>
 */
@AutoConfiguration(beforeName = "org.springframework.boot.data.jdbc.autoconfigure.DataJdbcRepositoriesAutoConfiguration")
@ConditionalOnClass(JdbcAggregateTemplate.class)
@ConditionalOnBean(PrefabCoreConfiguration.class)
@Import(PrefabJdbcDialect.class)
public class PrefabJdbcConfiguration extends AbstractJdbcConfiguration {
    private static final Logger log = LoggerFactory.getLogger(PrefabJdbcConfiguration.class);

    private final List<PolymorphicReadingConverter> polymorphicReadingConverters;

    private final List<DbColumnConverterContributor> dbColumnConverterContributors;

    private final JsonMapper jsonMapper;

    /**
     * Constructs a new PrefabJdbcConfiguration.
     */
    public PrefabJdbcConfiguration(List<PolymorphicReadingConverter> polymorphicReadingConverters, List<DbColumnConverterContributor> dbColumnConverterContributors, JsonMapper jsonMapper) {
        this.polymorphicReadingConverters = polymorphicReadingConverters;
        this.dbColumnConverterContributors = dbColumnConverterContributors;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public List<?> userConverters() {
        var converters = new ArrayList<>();
        converters.add(new BinaryContentToByteArrayConverter());
        converters.add(new ByteArrayToBinaryContentConverter());
        converters.addAll(polymorphicReadingConverters);
        dbColumnConverterContributors.stream()
                .flatMap(contributor -> contributor.converters().stream())
                .forEach(converters::add);
        return converters;
    }

    @Override
    public JdbcMappingContext jdbcMappingContext(
            Optional<NamingStrategy> namingStrategy,
            JdbcCustomConversions customConversions,
            RelationalManagedTypes jdbcManagedTypes
    ) {
        var mappingContext = new PrefabJdbcMappingContext(namingStrategy.orElse(new PrefabNamingStrategy()));
        mappingContext.setSimpleTypeHolder(new SingleValueRecordSimpleTypeHolder(customConversions.getSimpleTypeHolder()));
        mappingContext.setManagedTypes(jdbcManagedTypes);
        return mappingContext;
    }

    @Bean
    @Override
    public JdbcConverter jdbcConverter(
            JdbcMappingContext mappingContext,
            NamedParameterJdbcOperations operations,
            @Lazy RelationResolver relationResolver,
            JdbcCustomConversions conversions,
            JdbcDialect dialect
    ) {
        return new PrefabMappingJdbcConverter(
                mappingContext,
                relationResolver,
                conversions,
                new DefaultJdbcTypeFactory(operations.getJdbcOperations(), dialect.getArraySupport()),
                jsonMapper
        );
    }

    @Bean
    @Override
    public DataAccessStrategy dataAccessStrategyBean(
            NamedParameterJdbcOperations operations,
            JdbcConverter jdbcConverter,
            JdbcMappingContext context,
            JdbcDialect dialect
    ) {
        DataAccessStrategy defaultStrategy = super.dataAccessStrategyBean(operations, jdbcConverter, context, dialect);
        return new PrefabDataAccessStrategy(defaultStrategy, dialect.getLikeEscaper());
    }

    @Bean
    @Override
    public JdbcAggregateTemplate jdbcAggregateTemplate(
            ApplicationContext applicationContext,
            JdbcMappingContext mappingContext,
            JdbcConverter converter,
            DataAccessStrategy dataAccessStrategy
    ) {
        return new PrefabJdbcAggregateTemplate(applicationContext, mappingContext, converter, dataAccessStrategy);
    }

    /**
     * Provides the {@link RangeQueryExecutor} used by generated services for range filters.
     *
     * @param operations
     *         the JDBC aggregate operations
     * @param mappingContext
     *         the JDBC mapping context
     * @return the range query executor
     */
    @Bean
    @ConditionalOnMissingBean
    public RangeQueryExecutor rangeQueryExecutor(JdbcAggregateOperations operations, JdbcMappingContext mappingContext) {
        return new JdbcRangeQueryExecutor(operations, mappingContext);
    }

    /**
     * Provides the {@link FullTextQueryExecutor} used by generated services for full-text filters.
     *
     * @param jdbc
     *         the JDBC operations
     * @param mappingContext
     *         the JDBC mapping context
     * @param converter
     *         the JDBC converter
     * @param dialect
     *         the JDBC dialect
     * @param context
     *         the application context, which holds the {@code prefab.full-text.language} property and the language of
     *         the generated indexes
     * @return the full-text query executor
     */
    @Bean
    @ConditionalOnMissingBean
    public FullTextQueryExecutor fullTextQueryExecutor(
            NamedParameterJdbcOperations jdbc,
            JdbcMappingContext mappingContext,
            JdbcConverter converter,
            JdbcDialect dialect,
            ApplicationContext context
    ) {
        var settings = FullTextLanguageSettings.of(context.getEnvironment(), context.getClassLoader());
        settings.mismatch().ifPresent(configured -> log.warn(
                "{}={} differs from the language of the generated full-text indexes ({}), so full-text queries do not "
                        + "use the indexes and match differently. Remove the property to query with the language of "
                        + "the indexes, or set the compiler option -A{}={} and rebuild.",
                FullTextLanguages.PROPERTY, configured, settings.generated().orElseThrow(),
                FullTextLanguages.OPTION, configured));
        var executor = new JdbcFullTextQueryExecutor(jdbc, mappingContext, converter, dialect, settings.language());
        executor.validateConfiguration();
        return executor;
    }
}
