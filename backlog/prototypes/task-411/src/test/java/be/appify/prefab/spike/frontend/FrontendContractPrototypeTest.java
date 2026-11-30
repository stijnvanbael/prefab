package be.appify.prefab.spike.frontend;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Generates REST and the prototype tools frontend from the same aggregates in one compilation. The generated tools
 * compile against the generated service, which proves that the operation model plus the service are enough for a
 * frontend; the assertions show what is shared and where REST still holds logic of its own (decision-016).
 */
class FrontendContractPrototypeTest {

    private static Compilation compilation;

    @BeforeAll
    static void compile() {
        compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(JavaFileObjects.forResource("frontend/todo/Todo.java"),
                        JavaFileObjects.forResource("frontend/todo/Tag.java"));
    }

    @Test
    void bothFrontendsCompileAgainstOneGeneratedService() {
        assertThat(compilation).succeeded();

        var controller = generated("frontend.todo.infrastructure.http.TodoController");
        var tools = generated("frontend.todo.infrastructure.tools.TodoTools");

        assertThat(controller).contains("private final TodoService service;");
        assertThat(tools).contains("private final TodoService service;");
        assertThat(controller).contains("service.create(request)", "service.getById(id)", "service.complete(id)",
                "service.delete(id)");
        assertThat(tools).contains("service.create(request)", "service.getById(id)", "service.complete(id)",
                "service.delete(id)", "service.getList(query)");
    }

    @Test
    void oneSecurityDeclarationGivesBothFrontendsTheSameRules() {
        var controller = generated("frontend.todo.infrastructure.http.TodoController");
        var tools = generated("frontend.todo.infrastructure.tools.TodoTools");

        for (var rule : new String[] {
                "@PreAuthorize(\"hasAuthority('ROLE_PLANNER')\")",
                "@PreAuthorize(\"hasRole('READER')\")",
                "@PreAuthorize(\"hasRole('ADMIN')\")"}) {
            assertThat(controller).contains(rule);
            assertThat(tools).contains(rule);
        }
    }

    @Test
    void sharedServiceDoesNotEnforceSecurityOrValidationYet() {
        var service = generated("frontend.todo.application.TodoService");

        assertThat(service)
                .as("G1: authorization lives only in frontends")
                .doesNotContain("@PreAuthorize");
        assertThat(service)
                .as("G2: @Valid on service parameters is inert without @Validated")
                .contains("@Valid CreateTodoRequest request")
                .doesNotContain("@Validated");
    }

    @Test
    void selectionFollowsOperationThenAggregateThenFrontendDefault() {
        var controller = generated("frontend.todo.infrastructure.http.TodoController");
        var tools = generated("frontend.todo.infrastructure.tools.TodoTools");

        assertThat(controller).as("rename selects rest only").contains("rename(");
        assertThat(tools).doesNotContain("rename");
        assertThat(controller).as("INTERNAL beats every selection").doesNotContain("reopen(");
        assertThat(tools).doesNotContain("reopen");
        assertThat(compilation.generatedSourceFile("frontend.todo.infrastructure.http.TagController"))
                .as("REST exposes every public operation by default").isPresent();
        assertThat(compilation.generatedSourceFile("frontend.todo.infrastructure.tools.TagTools"))
                .as("the tools frontend is opt-in").isEmpty();
    }

    @Test
    void listDefaultSortIsOnlyAppliedByTheServiceForTheQueryOverload() {
        var service = generated("frontend.todo.application.TodoService");
        var controller = generated("frontend.todo.infrastructure.http.TodoController");

        assertThat(service).contains("query.sort().orElse(Sort.by(new Sort.Order(Sort.Direction.ASC, \"title\")))");
        assertThat(controller)
                .as("G4: REST passes a Pageable whose default sort comes from @SortDefault")
                .contains("@SortDefault.SortDefaults({@SortDefault(sort = \"title\"");
    }

    private static String generated(String qualifiedName) {
        try {
            return compilation.generatedSourceFile(qualifiedName)
                    .orElseThrow(() -> new AssertionError("Not generated: " + qualifiedName))
                    .getCharContent(false)
                    .toString();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + qualifiedName, e);
        }
    }
}
