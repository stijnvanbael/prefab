package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.operation.RequestGroup;
import be.appify.prefab.processor.AggregateManifest;
import java.util.List;
import java.util.Map;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.VariableElement;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RequestGroupsTest {
    @Test
    void groupsCreatesInOrderAndOnlyUsesUnionsForMixedOrPopulatedGroups() {
        var first = create("example.First", "shared", true);
        var separate = create("example.Separate", null, true);
        var second = create("example.Second", "shared", false);
        var emptyA = create("example.EmptyA", "empty", false);
        var emptyB = create("example.EmptyB", "empty", false);

        var groups = RequestGroups.groupCreates(List.of(first, separate, second, emptyA, emptyB));

        assertThat(groups.keySet()).containsExactly("group:shared", "operation:example.Separate", "group:empty");
        assertThat(groups.get("group:shared")).containsExactly(first, second);
        assertThat(RequestGroups.usesCreateUnion(groups.get("group:shared"))).isTrue();
        assertThat(RequestGroups.usesCreateUnion(groups.get("operation:example.Separate"))).isFalse();
        assertThat(RequestGroups.usesCreateUnion(groups.get("group:empty"))).isFalse();
    }

    private static Map.Entry<AggregateManifest, ExecutableElement> create(
            String name, String group, boolean hasParameter
    ) {
        var subtype = mock(AggregateManifest.class);
        when(subtype.qualifiedName()).thenReturn(name);
        var constructor = mock(ExecutableElement.class);
        if (group != null) {
            var annotation = mock(RequestGroup.class);
            when(annotation.value()).thenReturn(group);
            when(constructor.getAnnotation(RequestGroup.class)).thenReturn(annotation);
        }
        doReturn(hasParameter ? List.of(mock(VariableElement.class)) : List.of())
                .when(constructor).getParameters();
        return Map.entry(subtype, constructor);
    }
}
