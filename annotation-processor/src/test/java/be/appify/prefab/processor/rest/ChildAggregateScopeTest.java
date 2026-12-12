package be.appify.prefab.processor.rest;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class ChildAggregateScopeTest {

    private static final Compilation compilation = javac()
            .withProcessors(new PrefabProcessor())
            .compile(
                    sourceOf("rest/childscope/source/Project.java"),
                    sourceOf("rest/childscope/source/Task.java"),
                    sourceOf("rest/childscope/source/Plan.java"),
                    sourceOf("rest/childscope/source/Step.java"));

    @Test
    void service_givenChild_checksParentMembership() {
        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("rest.childscope.application.TaskService")
                .contentsAsUtf8String()
                .contains("public boolean belongsToParent(String parentId, String id)");
    }

    @Test
    void service_givenChild_offersParentScopedOverloadsReturningNotFoundForForeignParent() {
        assertThat(compilation).succeeded();
        var service = assertThat(compilation)
                .generatedSourceFile("rest.childscope.application.TaskService")
                .contentsAsUtf8String();
        service.contains("public Optional<Task> getById(String projectId, String id) {\n"
                + "        if (!belongsToParent(projectId, id)) {\n"
                + "            return Optional.empty();\n"
                + "        }\n"
                + "        return getById(id);");
        service.contains("public Optional<Task> rename(String projectId, String id, @Valid TaskRenameRequest request) {\n"
                + "        if (!belongsToParent(projectId, id)) {\n"
                + "            return Optional.empty();");
        service.contains("public void delete(String projectId, String id) {\n"
                + "        if (!belongsToParent(projectId, id)) {\n"
                + "            throw new NotFoundException(\"Task with id \" + id);");
    }

    @Test
    void service_givenChild_keepsUnscopedMethods() {
        assertThat(compilation)
                .generatedSourceFile("rest.childscope.application.TaskService")
                .contentsAsUtf8String()
                .contains("public Optional<Task> getById(String id)");
    }

    @Test
    void service_givenAggregateWithoutParent_hasNoScopedOverloads() {
        assertThat(compilation)
                .generatedSourceFile("rest.childscope.application.ProjectService")
                .contentsAsUtf8String()
                .doesNotContain("belongsToParent");
    }

    @Test
    void controller_givenChild_delegatesParentScopingToTheService() {
        assertThat(compilation).succeeded();
        var controller = assertThat(compilation)
                .generatedSourceFile("rest.childscope.infrastructure.http.TaskController")
                .contentsAsUtf8String();
        controller.contains("return toResponse(service.getById(projectId, id));");
        controller.contains("service.delete(projectId, id);");
        controller.contains("return toResponse(service.rename(projectId, id, request));");
        controller.doesNotContain("belongsToParent");
    }

    @Test
    void controller_givenChild_createLocationPointsToNestedPath() {
        assertThat(compilation)
                .generatedSourceFile("rest.childscope.infrastructure.http.TaskController")
                .contentsAsUtf8String()
                .contains("URI.create(\"/projects/\" + projectId + \"/tasks/\" + id)");
    }

    @Test
    void controller_givenParentNamedWithIdSuffix_doesNotDuplicateSuffix() {
        assertThat(compilation).succeeded();
        var controller = assertThat(compilation)
                .generatedSourceFile("rest.childscope.infrastructure.http.StepController")
                .contentsAsUtf8String();
        controller.contains("\"plans/{planId}/steps\"");
        controller.doesNotContain("planIdId");
    }
}
