package be.appify.prefab.spike.frontend;

import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.spike.frontend.FrontendSelection.DefaultPolicy;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class FrontendSelectionTest {

    @ParameterizedTest(name = "{0}: {1} on operation, {2} on aggregate, {3} default -> {4}")
    @CsvSource(delimiter = '|', textBlock = """
            PUBLIC   |          |          | ALL_PUBLIC | true
            PUBLIC   |          |          | EXPLICIT   | false
            INTERNAL |          |          | ALL_PUBLIC | false
            INTERNAL | mcp      | mcp      | EXPLICIT   | false
            PUBLIC   |          | mcp      | EXPLICIT   | true
            PUBLIC   |          | rest     | ALL_PUBLIC | false
            PUBLIC   | mcp      | rest     | EXPLICIT   | true
            PUBLIC   | rest     | mcp      | EXPLICIT   | false
            PUBLIC   | rest mcp |          | EXPLICIT   | true
            """)
    void resolvesWhetherTheMcpFrontendExposesAnOperation(
            Exposure exposure,
            String operationFrontends,
            String aggregateFrontends,
            DefaultPolicy defaultPolicy,
            boolean exposed
    ) {
        var operation = new OperationTraits(new Access(true, "", ""), exposure, ids(operationFrontends));

        var result = new FrontendSelection("mcp", defaultPolicy).exposes(operation, ids(aggregateFrontends));

        assertThat(result).isEqualTo(exposed);
    }

    private static Set<String> ids(String value) {
        return value == null ? Set.of() : Set.of(value.trim().split("\\s+"));
    }
}
