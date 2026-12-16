package be.appify.prefab.avro.processor;

import be.appify.prefab.avro.processor.AvscInterfaceResolver.Mapping;
import com.palantir.javapoet.ClassName;
import java.util.LinkedHashMap;
import java.util.List;
import javax.annotation.processing.Messager;
import javax.lang.model.element.Element;
import javax.tools.Diagnostic;
import org.apache.avro.Schema;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class AvscInterfaceResolverTest {

    private static final ClassName MARKER = ClassName.get("example", "Marker");

    private final Messager messager = mock(Messager.class);
    private final Element contract = mock(Element.class);

    @Test
    void blankNamespaceMatchesATypeWithoutNamespaceBeforeInferring() {
        var resolver = resolverFor(enumSchema("status", null), enumSchema("status", "other"));

        var resolved = resolver.resolve(List.of(new Mapping("", "status", MARKER)), true);

        assertThat(resolved).containsOnlyKeys("status");
        verifyNoInteractions(messager);
    }

    @Test
    void blankNamespaceInfersTheOnlyTypeWithThatName() {
        var resolver = resolverFor(enumSchema("status", "a.b"), enumSchema("kind", "a.c"));

        var resolved = resolver.resolve(List.of(new Mapping("", "status", MARKER)), true);

        assertThat(resolved).containsOnlyKeys("a.b.status");
        verifyNoInteractions(messager);
    }

    @Test
    void explicitNamespaceIsNotInferred() {
        var resolver = resolverFor(enumSchema("status", "a.b"));

        var resolved = resolver.resolve(List.of(new Mapping("a.c", "status", MARKER)), true);

        assertThat(resolved).isEmpty();
        verify(messager).printMessage(Diagnostic.Kind.WARNING, "@AvscInterface(name = \"status\", namespace = \"a.c\") "
                + "matches no named type in the schemas of this contract, so Marker is not implemented by any generated type. "
                + "Did you mean 'a.b.status'?", contract);
    }

    @Test
    void severalCandidatesAreAnErrorListingTheFullNames() {
        var resolver = resolverFor(enumSchema("status", "a.b"), enumSchema("status", "a.c"));

        var resolved = resolver.resolve(List.of(new Mapping("", "status", MARKER)), true);

        assertThat(resolved).isEmpty();
        verify(messager).printMessage(Diagnostic.Kind.ERROR, "@AvscInterface(name = \"status\") is ambiguous: "
                + "2 named types have that name (a.b.status, a.c.status). Specify namespace = ... to choose between them.",
                contract);
    }

    @Test
    void unmatchedMappingsAreNotReportedWhenNotAllSchemasCouldBeRead() {
        var resolver = resolverFor(enumSchema("status", "a.b"));

        var resolved = resolver.resolve(List.of(new Mapping("", "missing", MARKER)), false);

        assertThat(resolved).isEmpty();
        verify(messager, never()).printMessage(
                any(Diagnostic.Kind.class), contains("matches no named type"),
                any(Element.class));
    }

    private AvscInterfaceResolver resolverFor(Schema... schemas) {
        var named = new LinkedHashMap<String, Schema>();
        List.of(schemas).forEach(schema -> named.put(schema.getFullName(), schema));
        return new AvscInterfaceResolver(named, messager, contract);
    }

    private static Schema enumSchema(String name, String namespace) {
        return Schema.createEnum(name, null, namespace, List.of("A", "B"));
    }
}
