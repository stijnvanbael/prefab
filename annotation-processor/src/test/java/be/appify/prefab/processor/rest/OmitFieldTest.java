package be.appify.prefab.processor.rest;

import be.appify.prefab.processor.PrefabProcessor;
import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import org.junit.jupiter.api.Test;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class OmitFieldTest {
    private static final String USER = """
            package test.omit;

            import be.appify.prefab.core.annotations.Aggregate;
            import be.appify.prefab.core.annotations.Omit;
            import be.appify.prefab.core.annotations.operation.Create;
            import be.appify.prefab.core.annotations.operation.Filter;
            import be.appify.prefab.core.annotations.operation.GetById;
            import be.appify.prefab.core.annotations.operation.GetList;
            import be.appify.prefab.core.annotations.operation.Update;
            import be.appify.prefab.core.service.Reference;
            import org.springframework.data.annotation.Id;
            import org.springframework.data.annotation.Version;

            @Aggregate
            @GetById
            @GetList
            public record User(
                    @Id Reference<User> id,
                    @Version long version,
                    @Filter String email,
                    @Omit String passwordHash,
                    @Omit(writeOnly = true) String apiKey) {

                @Create
                public User(String email, String password, String apiKey) {
                    this(Reference.create(), 0L, email, "hash:" + password, apiKey);
                }

                @be.appify.prefab.core.annotations.rest.RestEndpoint(
                        operation = Update.class, path = "/email", method = "PUT")
                @Update
                public User changeEmail(String email) {
                    return new User(id, version, email, passwordHash, apiKey);
                }
            }
            """;

    private static final Compilation user = compile("test.omit.User", USER);

    @Test
    void responseRecordLeavesOutOmittedFields() {
        assertThat(user).succeeded();
        var response = assertThat(user).generatedSourceFile("test.omit.infrastructure.http.UserResponse")
                .contentsAsUtf8String();
        response.contains("String email");
        response.doesNotContain("passwordHash");
        response.doesNotContain("apiKey");
    }

    @Test
    void responseAssertionLeavesOutOmittedFields() {
        assertThat(user).succeeded();
        var assertion = assertThat(user)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "", "test/omit/infrastructure/http/UserResponseAssert.java")
                .contentsAsUtf8String();
        assertion.contains("hasEmail");
        assertion.doesNotContain("PasswordHash");
        assertion.doesNotContain("ApiKey");
    }

    @Test
    void omittedFieldsStayPersisted() {
        assertThat(user).succeeded();
        var migration = assertThat(user)
                .generatedFile(StandardLocation.CLASS_OUTPUT, "db/migration/V1__generated.sql")
                .contentsAsUtf8String();
        migration.contains("password_hash");
        migration.contains("api_key");
    }

    @Test
    void createRequestAcceptsOnlyWriteOnlyOmittedFields() {
        assertThat(user).succeeded();
        var request = assertThat(user).generatedSourceFile("test.omit.application.CreateUserRequest")
                .contentsAsUtf8String();
        request.contains("String password");
        request.contains("String apiKey");
        request.doesNotContain("passwordHash");
    }

    @Test
    void listServiceOnlyAllowsSortingByResponseFieldsAndNeverByOmittedFields() {
        assertThat(user).succeeded();
        assertThat(user).generatedSourceFile("test.omit.application.UserService")
                .contentsAsUtf8String()
                .contains("Set.of(\"email\", \"id\", \"version\")");
    }

    @Test
    void aggregateWithoutOmittedFieldsAllowsSortingByAllFields() {
        var compilation = compile("test.omit.Note", """
                package test.omit;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.GetList;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate
                @GetList
                public record Note(@Id String id, @Version long version, String title) {}
                """);

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.omit.application.NoteService")
                .contentsAsUtf8String()
                .contains("Set.of(\"id\", \"title\", \"version\")");
    }

    @Test
    void polymorphicSubtypeResponseLeavesOutOmittedFields() {
        var compilation = compile("test.omit.Account", """
                package test.omit;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Omit;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.GetById;
                import be.appify.prefab.core.annotations.operation.GetList;
                import be.appify.prefab.core.annotations.operation.RequestGroup;
                import be.appify.prefab.core.service.Reference;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate
                @GetById
                @GetList
                public sealed interface Account permits Account.Personal, Account.Business {
                    record Personal(@Id Reference<Account> id, @Version long version, String name,
                            @Omit String pin) implements Account {
                        @Create
                        @RequestGroup("create")
                        public Personal(String name, String code) {
                            this(Reference.create(), 0L, name, "pin:" + code);
                        }
                    }

                    record Business(@Id Reference<Account> id, @Version long version, String company)
                            implements Account {
                        @Create
                        @RequestGroup("create")
                        public Business(String company) {
                            this(Reference.create(), 0L, company);
                        }
                    }
                }
                """);

        assertThat(compilation).succeeded();
        var response = assertThat(compilation).generatedSourceFile("test.omit.infrastructure.http.AccountResponse")
                .contentsAsUtf8String();
        response.contains("String name");
        response.doesNotContain("pin");
        var service = assertThat(compilation).generatedSourceFile("test.omit.application.AccountService")
                .contentsAsUtf8String();
        service.contains("Set.of(\"company\", \"id\", \"name\", \"version\")");
        service.doesNotContain("\"pin\"");
    }

    @Test
    void omittedIdentifierFailsCompilation() {
        var compilation = compile("test.omit.Thing", """
                package test.omit;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Omit;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate
                public record Thing(@Id @Omit String id, @Version long version) {}
                """);

        assertThat(compilation).hadErrorContaining("[@Omit]");
        assertThat(compilation).hadErrorContaining("the identifier cannot be omitted");
    }

    @Test
    void omittedFieldOfValueObjectFailsCompilation() {
        var compilation = compile("test.omit.Thing", """
                package test.omit;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Omit;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate
                public record Thing(@Id String id, @Version long version, Credentials credentials) {
                    public record Credentials(String login, @Omit String secret) {}
                }
                """);

        assertThat(compilation).hadErrorContaining("[@Omit]");
        assertThat(compilation).hadErrorContaining("only fields of an aggregate can be omitted");
    }

    @Test
    void omittedFilterFailsCompilation() {
        var compilation = compile("test.omit.Thing", """
                package test.omit;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Omit;
                import be.appify.prefab.core.annotations.operation.Filter;
                import be.appify.prefab.core.annotations.operation.GetList;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate
                @GetList
                public record Thing(@Id String id, @Version long version, @Omit @Filter String secret) {}
                """);

        assertThat(compilation).hadErrorContaining("cannot be combined with @Filter");
    }

    @Test
    void omittedAutocompleteFailsCompilation() {
        var compilation = compile("test.omit.Thing", """
                package test.omit;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Omit;
                import be.appify.prefab.core.annotations.operation.Autocomplete;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate
                public record Thing(@Id String id, @Version long version, @Omit @Autocomplete String secret) {}
                """);

        assertThat(compilation).hadErrorContaining("cannot be combined with @Autocomplete");
    }

    @Test
    void omittedDefaultSortFailsCompilation() {
        var compilation = compile("test.omit.Thing", """
                package test.omit;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Omit;
                import be.appify.prefab.core.annotations.operation.GetList;
                import be.appify.prefab.core.annotations.operation.SortOrder;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate
                @GetList(sorted = @SortOrder(property = "secret"))
                public record Thing(@Id String id, @Version long version, @Omit String secret) {}
                """);

        assertThat(compilation).hadErrorContaining("would reveal it");
    }

    @Test
    void createParameterNamedLikeOmittedFieldFailsCompilation() {
        var compilation = compile("test.omit.Thing", """
                package test.omit;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Omit;
                import be.appify.prefab.core.annotations.operation.Create;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;
                import java.util.UUID;

                @Aggregate
                public record Thing(@Id String id, @Version long version, @Omit String secret) {
                    @Create
                    public Thing(String secret) {
                        this(UUID.randomUUID().toString(), 0L, secret);
                    }
                }
                """);

        assertThat(compilation).hadErrorContaining("would accept the omitted field");
        assertThat(compilation).hadErrorContaining("@Omit(writeOnly = true)");
    }

    @Test
    void updateParameterNamedLikeOmittedFieldFailsCompilation() {
        var compilation = compile("test.omit.Thing", """
                package test.omit;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Omit;
                import be.appify.prefab.core.annotations.operation.Update;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate
                public record Thing(@Id String id, @Version long version, @Omit String secret) {
                    @be.appify.prefab.core.annotations.rest.RestEndpoint(
                            operation = Update.class, path = "/secret", method = "PUT")
                    @Update
                    public Thing changeSecret(String secret) {
                        return new Thing(id, version, secret);
                    }
                }
                """);

        assertThat(compilation).hadErrorContaining("would accept the omitted field");
    }

    @Test
    void viewContainingOmittedFieldFailsCompilation() {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                source("test.omit.Thing", """
                        package test.omit;

                        import be.appify.prefab.core.annotations.Aggregate;
                        import be.appify.prefab.core.annotations.Omit;
                        import be.appify.prefab.core.annotations.operation.GetList;
                        import org.springframework.data.annotation.Id;
                        import org.springframework.data.annotation.Version;

                        @Aggregate
                        @GetList
                        public record Thing(@Id String id, @Version long version, String name, @Omit String secret) {}
                        """),
                source("test.omit.ThingView", """
                        package test.omit;

                        import be.appify.prefab.core.annotations.operation.GetList;
                        import be.appify.prefab.core.annotations.operation.ViewOf;

                        @ViewOf(Thing.class)
                        @GetList
                        public record ThingView(String name, String secret) {}
                        """));

        assertThat(compilation).hadErrorContaining("[@ViewOf] ThingView: field 'secret' is omitted");
    }

    private static Compilation compile(String name, String source) {
        return javac().withProcessors(new PrefabProcessor()).compile(source(name, source));
    }

    private static JavaFileObject source(String name, String source) {
        return JavaFileObjects.forSourceString(name, source);
    }
}
