package be.appify.prefab.processor.owner;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.tools.StandardLocation;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class OwnerPluginTest {

    private static Compilation compile(String source) {
        return javac().withProcessors(new PrefabProcessor()).compile(sourceOf(source));
    }

    private static String service(Compilation compilation, String type) {
        assertThat(compilation).succeeded();
        try {
            return compilation.generatedSourceFile(type)
                    .orElseThrow()
                    .getCharContent(true)
                    .toString();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read generated source " + type, e);
        }
    }

    private static String noteService() {
        return service(compile("owner/note/source/Note.java"), "owner.note.application.NoteService");
    }

    @Test
    void ownerIsNotPartOfTheCreateRequest() {
        var compilation = compile("owner/note/source/Note.java");

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("owner.note.application.CreateNoteRequest")
                .contentsAsUtf8String().doesNotContain("createdBy");
    }

    @Test
    void serviceResolvesTheScopeWithTheBypassAuthorities() {
        assertThatContains(noteService(),
                "OwnerContextProvider ownerContextProvider",
                "private OwnerScope ownerScope()",
                "ownerContextProvider.scope(List.of(\"ROLE_ADMIN\"))");
    }

    @Test
    void createSetsTheOwnerFromThePrincipal() {
        assertThatContains(noteService(), "ownerContextProvider.requireOwnerId()");
    }

    @Test
    void getByIdUpdateAndDeleteOnlyFindOwnRecords() {
        var service = noteService();

        Assertions.assertThat(service.split("ownerScope\\(\\)\\.permits\\((aggregate|found)\\.createdBy\\(\\)\\)", -1).length - 1)
                .as("getById, update and delete each apply the owner predicate")
                .isGreaterThanOrEqualTo(3);
    }

    @Test
    void getListAnswersAnEmptyPageWithoutQueryingWhenNothingIsReachable() {
        assertThatContains(noteService(), "ownerScope().isDenied()", "Page.empty(pageable)");
    }

    @Test
    void getListRestrictsTheQueryToTheOwnerBeforePaging() {
        assertThatContains(noteService(),
                "ownerScope().restrictedTo().orElse(null)",
                ".withMatcher(\"createdBy\", ExampleMatcher.GenericPropertyMatchers.caseSensitive().exact())");
    }

    @Test
    void referenceOwnerIsConvertedToAndFromItsIdentifier() {
        var service = service(compile("owner/reference/source/Document.java"),
                "owner.reference.application.DocumentService");

        assertThatContains(service,
                "Reference.fromId(ownerContextProvider.requireOwnerId())",
                "ownerScope().permits(aggregate.owner().id())",
                "ownerScope().restrictedTo().<Reference<Document>>map(Reference::fromId)");
    }

    @Test
    void tenantAndOwnerScopesAreCombinedInTheListQuery() {
        var service = service(compile("owner/combined/source/Ticket.java"),
                "owner.combined.application.TicketService");

        assertThatContains(service,
                "tenantContextProvider.currentTenantId().orElse(null)",
                "ownerScope().restrictedTo().orElse(null)",
                ".withMatcher(\"createdBy\"",
                ".withMatcher(\"organisationId\"");
    }

    @Test
    void createOrUpdateAnswersNotFoundForAnotherOwnersRecord() {
        var service = service(compile("owner/putnote/source/Note.java"), "owner.putnote.application.NoteService");

        assertThatContains(service, "!ownerScope().permits(aggregate.createdBy())", "ownerContextProvider.requireOwnerId()");
    }

    @Test
    void autocompleteSuggestsOnlyValuesInTheScopeOfTheCurrentTenantAndOwner() {
        var service = service(compile("owner/autocomplete/source/Contact.java"),
                "owner.autocomplete.application.ContactService");

        assertThatContains(service,
                "ownerScope().isDenied()",
                "tenantContextProvider.currentTenantId().orElse(null), ownerScope().restrictedTo().orElse(null)");
    }

    @Test
    void autocompleteQueryIsRestrictedInTheDatabase() {
        var compilation = compile("owner/autocomplete/source/Contact.java");

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("owner.autocomplete.application.ContactRepository")
                .contentsAsUtf8String().contains("scope = {\"organisationId\", \"createdBy\"}");
    }

    @Test
    void migrationIndexesTheOwnerColumnAndRequiresAValue() {
        var compilation = compile("owner/dbmigration/source/Note.java");

        assertThat(compilation).succeeded();
        var migration = assertThat(compilation)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "db/migration/V1__generated.sql")
                .contentsAsUtf8String();
        migration.contains("\"created_by\" VARCHAR (255) NOT NULL");
        migration.contains("CREATE INDEX \"note_created_by_ix\" ON \"note\" (\"created_by\")");
    }

    @Test
    void aggregatesWithoutOwnerAreNotAffected() {
        var service = service(compile("tenant/project/source/Project.java"), "tenant.project.application.ProjectService");

        Assertions.assertThat(service).doesNotContain("ownerScope").doesNotContain("OwnerContextProvider");
    }

    @Test
    void compilationFailsIfOwnerIsNullable() {
        assertThat(compile("owner/nullable/source/Product.java")).hadErrorContaining("[@Owner] createdBy");
    }

    @Test
    void compilationFailsIfMultipleOwnersAreDeclared() {
        assertThat(compile("owner/multiple/source/Product.java")).hadErrorContaining("only one @Owner field");
    }

    @Test
    void compilationFailsIfOwnerHasAnUnsupportedType() {
        assertThat(compile("owner/wrongtype/source/Product.java")).hadErrorContaining("must be a String or a Reference");
    }

    @Test
    void compilationFailsIfOwnerIsInTheCreateConstructor() {
        assertThat(compile("owner/increate/source/Product.java"))
                .hadErrorContaining("must not appear in @Create constructor");
    }

    @Test
    void compilationFailsIfOwnerIsAnUpdateParameter() {
        assertThat(compile("owner/inupdate/source/Product.java"))
                .hadErrorContaining("must not appear in @Update method");
    }

    @Test
    void compilationFailsOnPolymorphicAggregates() {
        assertThat(compile("owner/polymorphic/source/Shape.java"))
                .hadErrorContaining("not supported on polymorphic aggregates");
    }

    private static void assertThatContains(String service, String... fragments) {
        for (var fragment : fragments) {
            Assertions.assertThat(service).contains(fragment);
        }
    }
}
