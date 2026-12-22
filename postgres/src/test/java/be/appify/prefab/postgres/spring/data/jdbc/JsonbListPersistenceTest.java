package be.appify.prefab.postgres.spring.data.jdbc;

import be.appify.prefab.core.annotations.DbDocument;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.postgresql.util.PGobject;
import org.springframework.data.annotation.Id;
import org.springframework.data.jdbc.core.convert.DefaultDataAccessStrategy;
import org.springframework.data.jdbc.core.convert.Identifier;
import org.springframework.data.jdbc.core.convert.InsertStrategyFactory;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.jdbc.core.convert.JdbcTypeFactory;
import org.springframework.data.jdbc.core.convert.QueryMappingConfiguration;
import org.springframework.data.jdbc.core.convert.RelationResolver;
import org.springframework.data.jdbc.core.convert.SqlGeneratorSource;
import org.springframework.data.jdbc.core.convert.SqlParametersFactory;
import org.springframework.data.jdbc.core.dialect.JdbcPostgresDialect;
import org.springframework.data.relational.core.conversion.IdValueSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcOperations;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import tools.jackson.databind.json.JsonMapper;

import java.sql.JDBCType;
import java.util.Arrays;
import java.util.List;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JsonbListPersistenceTest {
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final PrefabJdbcMappingContext context = new PrefabJdbcMappingContext(new PrefabNamingStrategy());
    private final PrefabMappingJdbcConverter converter = new PrefabMappingJdbcConverter(
            context, mock(RelationResolver.class), new JdbcCustomConversions(), mock(JdbcTypeFactory.class), mapper);
    private final NamedParameterJdbcOperations jdbc = mock(NamedParameterJdbcOperations.class);
    private final DefaultDataAccessStrategy strategy = new DefaultDataAccessStrategy(
            new SqlGeneratorSource(context, converter, JdbcPostgresDialect.INSTANCE), context, converter, jdbc,
            new SqlParametersFactory(context, converter), new InsertStrategyFactory(jdbc, JdbcPostgresDialect.INSTANCE),
            QueryMappingConfiguration.EMPTY);

    @ParameterizedTest
    @CsvSource({"false, false", "true, false", "false, true", "true, true"})
    void mixedVersionListsUseDeclaredTypeIdsAndRoundTrip(boolean reversed, boolean insert) {
        HistoryEntry legacy = new LegacyEntry("old");
        HistoryEntry current = new CurrentEntry("new");
        var entries = reversed ? List.of(current, legacy) : List.of(legacy, current);

        var stored = jsonb(save(entries, insert));

        var json = mapper.readTree(stored.getValue());
        assertThat(json.get(0).get("type").asString()).isEqualTo(reversed ? "entry.v2" : "entry.v1");
        assertThat(json.get(1).get("type").asString()).isEqualTo(reversed ? "entry.v1" : "entry.v2");
        var property = context.getRequiredPersistentEntity(History.class).getRequiredPersistentProperty("entries");
        var restored = requireNonNull((List<?>) converter.readValue(stored, property.getTypeInformation()));
        assertThat(restored).isEqualTo(entries);
        assertThat(restored.get(0)).isExactlyInstanceOf(entries.get(0).getClass());
        assertThat(restored.get(1)).isExactlyInstanceOf(entries.get(1).getClass());
    }

    @Test
    void emptyDocumentListsRemainJsonbArrays() {
        var stored = jsonb(save(List.of(), false));
        assertThat(stored.getValue()).isEqualTo("[]");
    }

    @Test
    void nullDocumentListsRemainNull() {
        assertThat(save(null, false).getValue("entries")).isNull();
    }

    @Test
    void nullFirstElementsDoNotAffectTypeIds() {
        var entries = Arrays.<HistoryEntry>asList(null, new LegacyEntry("old"), new CurrentEntry("new"));

        var stored = jsonb(save(entries, false));

        var json = mapper.readTree(stored.getValue());
        assertThat(json.get(0).isNull()).isTrue();
        assertThat(json.get(1).get("type").asString()).isEqualTo("entry.v1");
        assertThat(json.get(2).get("type").asString()).isEqualTo("entry.v2");
        var property = context.getRequiredPersistentEntity(History.class).getRequiredPersistentProperty("entries");
        assertThat(converter.readValue(stored, property.getTypeInformation())).isEqualTo(entries);
    }

    @Test
    void nestedGenericDocumentElementsRetainTheirDeclaredTypes() {
        var entries = List.of(
                new Envelope<HistoryEntry>(new LegacyEntry("old")),
                new Envelope<HistoryEntry>(new CurrentEntry("new")));
        var entity = context.getRequiredPersistentEntity(EnvelopeHistory.class);
        var property = entity.getRequiredPersistentProperty("entries");
        var value = entity.getPropertyAccessor(new EnvelopeHistory(1L, entries)).getProperty(property);

        var stored = (PGobject) requireNonNull(converter.writeJdbcValue(
                value, converter.getColumnType(property), converter.getTargetSqlType(property)).getValue());

        var json = mapper.readTree(stored.getValue());
        assertThat(json.get(0).get("payload").get("type").asString()).isEqualTo("entry.v1");
        assertThat(json.get(1).get("payload").get("type").asString()).isEqualTo("entry.v2");
        assertThat(converter.readValue(stored, property.getTypeInformation())).isEqualTo(entries);
    }

    private SqlParameterSource save(List<HistoryEntry> entries, boolean insert) {
        when(jdbc.update(anyString(), any(SqlParameterSource.class))).thenReturn(1);

        var aggregate = new History(1L, entries);
        if (insert) {
            strategy.insert(aggregate, History.class, Identifier.empty(), IdValueSource.PROVIDED);
        } else {
            assertThat(strategy.update(aggregate, History.class)).isTrue();
        }
        assertThat(aggregate.entries()).isSameAs(entries);

        var parameters = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).update(anyString(), parameters.capture());
        assertThat(parameters.getValue().getSqlType("entries")).isEqualTo(JDBCType.OTHER.getVendorTypeNumber());
        var property = context.getRequiredPersistentEntity(History.class).getRequiredPersistentProperty("entries");
        assertThat(converter.getColumnType(property)).isEqualTo(PGobject.class);
        if (entries != null) {
            assertThat(parameters.getValue().getValue("entries")).isInstanceOf(PGobject.class);
            var stored = jsonb(parameters.getValue());
            assertThat(stored.getType()).isEqualTo("jsonb");
        }
        return parameters.getValue();
    }

    private static PGobject jsonb(SqlParameterSource parameters) {
        return (PGobject) requireNonNull(parameters.getValue("entries"));
    }

    record History(@Id Long id, @DbDocument List<HistoryEntry> entries) {
    }

    record EnvelopeHistory(@Id Long id, @DbDocument List<Envelope<HistoryEntry>> entries) {
    }

    record Envelope<T>(T payload) {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes({
            @JsonSubTypes.Type(value = LegacyEntry.class, name = "entry.v1"),
            @JsonSubTypes.Type(value = CurrentEntry.class, name = "entry.v2")
    })
    interface HistoryEntry {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes(@JsonSubTypes.Type(value = LegacyEntry.class, name = "entry.v1"))
    interface V1Entry extends HistoryEntry {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes(@JsonSubTypes.Type(value = CurrentEntry.class, name = "entry.v2"))
    interface V2Entry extends HistoryEntry {
    }

    record LegacyEntry(String value) implements V1Entry {
    }

    record CurrentEntry(String value) implements V2Entry {
    }
}
