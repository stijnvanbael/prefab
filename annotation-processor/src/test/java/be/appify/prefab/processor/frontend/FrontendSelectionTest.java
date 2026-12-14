package be.appify.prefab.processor.frontend;

import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.processor.operation.Access;
import be.appify.prefab.processor.operation.Input;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.Result;
import be.appify.prefab.processor.operation.ResultKind;
import be.appify.prefab.processor.operation.ServiceBinding;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class FrontendSelectionTest {

    private static Operation operation(Exposure exposure, Set<String> frontends) {
        return new Operation.GetById(new Operation.Header("getById", "Get", new ServiceBinding("S", "getById", List.of()),
                Input.none(), new Result(ResultKind.NONE, Optional.empty(), false, List.of()),
                new Access(true, "", ""), exposure, frontends, null));
    }

    private static Set<String> ids(String csv) {
        return csv == null || csv.isBlank() ? Set.of() : Set.of(csv.split("\\|"));
    }

    @ParameterizedTest(name = "{0} frontend {1}, {2} operation selects [{3}], aggregate selects [{4}] -> {5}")
    @CsvSource(delimiter = ';', nullValues = "-", value = {
            // ALL_PUBLIC: nothing selected means every public operation (REST, GraphQL, Thymeleaf)
            "ALL_PUBLIC; rest; PUBLIC; -; -; true",
            "ALL_PUBLIC; rest; INTERNAL; -; -; false",
            // an aggregate that selects other frontends hides its operations from this one
            "ALL_PUBLIC; rest; PUBLIC; -; mcp; false",
            "ALL_PUBLIC; rest; PUBLIC; -; rest|mcp; true",
            // the operation's selection replaces the aggregate's, in both directions
            "ALL_PUBLIC; rest; PUBLIC; rest; mcp; true",
            "ALL_PUBLIC; rest; PUBLIC; mcp; rest; false",
            // INTERNAL always wins
            "ALL_PUBLIC; rest; INTERNAL; rest; rest; false",
            // EXPLICIT: only what selects the frontend (MCP)
            "EXPLICIT; mcp; PUBLIC; -; -; false",
            "EXPLICIT; mcp; PUBLIC; mcp; -; true",
            "EXPLICIT; mcp; PUBLIC; -; mcp; true",
            "EXPLICIT; mcp; PUBLIC; rest; mcp; false",
            "EXPLICIT; mcp; PUBLIC; mcp; rest; true",
            "EXPLICIT; mcp; INTERNAL; mcp; mcp; false",
            // a third-party frontend selects itself by its own id
            "EXPLICIT; custom; PUBLIC; custom|rest; -; true",
            "EXPLICIT; custom; PUBLIC; rest; custom; false"
    })
    void decidesWhetherAFrontendExposesAnOperation(
            FrontendPolicy policy,
            String frontend,
            Exposure exposure,
            String operationFrontends,
            String aggregateFrontends,
            boolean expected
    ) {
        var selection = new FrontendSelection(frontend, policy);

        var exposed = selection.exposes(operation(exposure, ids(operationFrontends)), ids(aggregateFrontends));

        assertThat(exposed).isEqualTo(expected);
    }

    @Test
    void pairedCreateRequiresBothOperationsToSelectTheFrontend() {
        var createHeader = new Operation.Header(
                "create",
                "Create",
                new ServiceBinding("S", "create", List.of()),
                Input.none(),
                new Result(ResultKind.NONE, Optional.empty(), false, List.of()),
                new Access(true, "", ""),
                Exposure.PUBLIC,
                Set.of("rest"),
                null);
        var pairedUpdate = new Operation.PairedUpdate(
                "rename",
                List.of(),
                Input.none(),
                new Access(true, "", ""),
                Exposure.PUBLIC,
                Set.of("mcp"),
                null);
        var create = new Operation.Create(
                createHeader, Optional.empty(), Optional.of("id"), Optional.of(pairedUpdate));

        assertThat(new FrontendSelection("rest", FrontendPolicy.ALL_PUBLIC).exposes(create, Set.of()))
                .isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"all", "ALL", " all ", "explicit", "Explicit"})
    void parsesTheDefaultPolicyOption(String value) {
        assertThat(FrontendPolicy.parse(value)).isPresent();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "none", "public", "ALL_PUBLIC"})
    void rejectsOtherDefaultPolicyValues(String value) {
        assertThat(FrontendPolicy.parse(value)).isEmpty();
    }

    @Test
    void optionOverridesTheDefaultPolicyOfAFrontend() {
        var mcp = new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT);
        var rest = new CapturingFrontend("rest", FrontendPolicy.ALL_PUBLIC);
        var frontends = Frontends.of(List.of(mcp, rest), Map.of("prefab.frontend.mcp.default", "all"));

        assertThat(frontends.selectionOf(mcp).policy()).isEqualTo(FrontendPolicy.ALL_PUBLIC);
        assertThat(frontends.selectionOf(rest).policy()).isEqualTo(FrontendPolicy.ALL_PUBLIC);
        assertThat(frontends.problems()).isEmpty();
    }

    @Test
    void restIsAbsentWhenItsModuleIsNotOnTheProcessorPath() {
        var frontends = Frontends.of(List.of(), Map.of());

        assertThat(frontends.ids()).isEmpty();
        assertThat(frontends.selection("rest").policy()).isEqualTo(FrontendPolicy.EXPLICIT);
    }

    @Test
    void reportsOptionsWithAnInvalidValueOrAnUnknownFrontend() {
        var frontends = Frontends.of(List.of(new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT)),
                Map.of("prefab.frontend.mcp.default", "sometimes", "prefab.frontend.graphql.default", "all"));

        assertThat(frontends.problems()).hasSize(2);
        assertThat(frontends.problems().get(0)).contains("graphql").contains("prefab-graphql");
        assertThat(frontends.problems().get(1)).contains("prefab.frontend.mcp.default=sometimes")
                .contains("'all' or 'explicit'");
    }

    @Test
    void namesTheModuleToAddForAKnownFrontendAndHintsAtTheSpellingOtherwise() {
        var frontends = Frontends.of(List.of(), Map.of());

        assertThat(frontends.unknownIdMessage("mcp")).contains("add the prefab-mcp module")
                .contains("Available frontends: (none)");
        assertThat(frontends.unknownIdMessage("mpc")).contains("check the spelling");
    }

    @Test
    void suggestsTheClosestAvailableFrontend() {
        var frontends = Frontends.of(List.of(new CapturingFrontend("mcp", FrontendPolicy.EXPLICIT)), Map.of());

        assertThat(frontends.unknownIdMessage("mpc")).contains("Available frontends: mcp. Did you mean 'mcp'?");
        assertThat(frontends.unknownIdMessage("graphql")).doesNotContain("Did you mean");
    }
}
