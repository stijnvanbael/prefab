package be.appify.prefab.processor;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

import com.google.testing.compile.JavaFileObjects;
import javax.tools.JavaFileObject;
import org.junit.jupiter.api.Test;

class ViewOfIntegrationTest {

    @Test
    void generatesFieldMappedViewEndpointsAndTestSupport() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        sourceOf("""
                                package test.view;

                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.operation.GetById;
                                import be.appify.prefab.core.annotations.operation.GetList;
                                import be.appify.prefab.core.annotations.operation.Filter;
                                import org.springframework.data.annotation.Id;
                                import org.springframework.data.annotation.Version;

                                @Aggregate
                                @GetById
                                @GetList
                                public record Item(@Id String id, @Version long version, @Filter String name) {}
                                """, "test.view.Item"),
                        sourceOf("""
                                package test.view;

                                import be.appify.prefab.core.annotations.operation.GetById;
                                import be.appify.prefab.core.annotations.operation.GetList;
                                import be.appify.prefab.core.annotations.operation.ViewOf;

                                @ViewOf(Item.class)
                                @GetById
                                @GetList
                                public record ItemSummary(String name) {}
                                """, "test.view.ItemSummary"));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("test.view.application.ItemSummaryService")
                .contentsAsUtf8String()
                .contains("return new ItemSummary(aggregate.name())");
        assertThat(compilation)
                .generatedSourceFile("test.view.application.ItemSummaryService")
                .contentsAsUtf8String()
                .contains("itemService.getList(pageable, name)");
        assertThat(compilation)
                .generatedSourceFile("test.view.application.ItemSummaryService")
                .contentsAsUtf8String()
                .contains("var pageable = listPaging.resolve(requested, Sort.unsorted(), Set.of(\"name\"))");
        assertThat(compilation)
                .generatedSourceFile("test.view.infrastructure.http.ItemSummaryController")
                .contentsAsUtf8String()
                .contains("service.getList(pageable, principal, name)");
        assertThat(compilation)
                .generatedSourceFile("test.view.infrastructure.http.ItemSummaryController")
                .contentsAsUtf8String()
                .contains("service.getById(id, principal)");
        assertThat(compilation)
                .generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT, "test/view/ItemSummaryClient.java")
                .contentsAsUtf8String()
                .contains("class ItemSummaryClient");
        assertThat(compilation)
                .generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT, "test/view/ItemSummaryClient.java")
                .contentsAsUtf8String()
                .contains("findItemSummaries");
        assertThat(compilation)
                .generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT, "test/view/ItemSummaryClient.java")
                .contentsAsUtf8String()
                .contains("request.queryParam(\"name\", String.valueOf(name))");
        assertThat(compilation)
                .generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT, "test/view/ItemSummaryMother.java")
                .contentsAsUtf8String()
                .contains("class ItemSummaryMother");
    }

    @Test
    void readViewControllerAndClientOnlyExposeSelectedOperations() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(
                        sourceOf("""
                                package test.selectedview;
                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.operation.GetById;
                                import be.appify.prefab.core.annotations.operation.GetList;
                                import org.springframework.data.annotation.Id;
                                @Aggregate
                                @GetById
                                @GetList
                                public record Item(@Id String id, String name) {}
                                """, "test.selectedview.Item"),
                        sourceOf("""
                                package test.selectedview;
                                import be.appify.prefab.core.annotations.Frontend;
                                import be.appify.prefab.core.annotations.operation.GetById;
                                import be.appify.prefab.core.annotations.operation.GetList;
                                import be.appify.prefab.core.annotations.operation.ViewOf;
                                @ViewOf(Item.class)
                                @GetById(frontends = Frontend.REST)
                                @GetList
                                public record ItemSummary(String name) {}
                                """, "test.selectedview.ItemSummary"));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.selectedview.application.ItemSummaryService")
                .contentsAsUtf8String().contains("getList(");
        assertThat(compilation).generatedSourceFile("test.selectedview.infrastructure.http.ItemSummaryController")
                .contentsAsUtf8String().contains("getById(");
        assertThat(compilation).generatedSourceFile("test.selectedview.infrastructure.http.ItemSummaryController")
                .contentsAsUtf8String().doesNotContain("getList(");
        assertThat(compilation).generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT,
                        "test/selectedview/ItemSummaryClient.java")
                .contentsAsUtf8String().doesNotContain("findItemSummaries(");
    }

    @Test
    void readViewRoutesAreSharedByControllerAndTestClient() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        sourceOf("""
                                package test.viewroutes;
                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.operation.GetById;
                                import be.appify.prefab.core.annotations.operation.GetList;
                                import org.springframework.data.annotation.Id;
                                @Aggregate
                                @GetById
                                @GetList
                                public record Item(@Id String id, String name) {}
                                """, "test.viewroutes.Item"),
                        sourceOf("""
                                package test.viewroutes;
                                import be.appify.prefab.core.annotations.operation.GetById;
                                import be.appify.prefab.core.annotations.operation.GetList;
                                import be.appify.prefab.core.annotations.operation.ViewOf;
                                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                                @ViewOf(Item.class)
                                @GetById
                                @GetList
                                @RestEndpoint(operation = GetById.class, path = "/{id}/details")
                                @RestEndpoint(operation = GetList.class, method = "POST", path = "/search")
                                public record ItemSummary(String name) {}
                                """, "test.viewroutes.ItemSummary"));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.viewroutes.infrastructure.http.ItemSummaryController")
                .contentsAsUtf8String().contains("path = \"/{id}/details\"");
        assertThat(compilation).generatedSourceFile("test.viewroutes.infrastructure.http.ItemSummaryController")
                .contentsAsUtf8String().contains("path = \"/search\"");
        assertThat(compilation).generatedSourceFile("test.viewroutes.infrastructure.http.ItemSummaryController")
                .contentsAsUtf8String().contains("method = RequestMethod.POST");
        assertThat(compilation).generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT,
                        "test/viewroutes/ItemSummaryClient.java")
                .contentsAsUtf8String().contains("get(\"/item-summaries/{id}/details\", id)");
        assertThat(compilation).generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT,
                        "test/viewroutes/ItemSummaryClient.java")
                .contentsAsUtf8String().contains("post(\"/item-summaries/search\")");
    }

    @Test
    void usesBatchAssemblerWhenFieldMappingIsNotAvailable() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        sourceOf("""
                                package test.viewassembler;

                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.Exposure;
                                import be.appify.prefab.core.annotations.operation.GetList;
                                import org.springframework.data.annotation.Id;

                                @Aggregate(exposure = Exposure.INTERNAL)
                                @GetList
                                public record Item(@Id String id, String label) {}
                                """, "test.viewassembler.Item"),
                        sourceOf("""
                                package test.viewassembler;

                                import be.appify.prefab.core.annotations.operation.GetList;
                                import be.appify.prefab.core.annotations.operation.ViewOf;

                                @ViewOf(Item.class)
                                @GetList
                                public record ItemSummary(String title) {}
                                """, "test.viewassembler.ItemSummary"),
                        sourceOf("""
                                package test.viewassembler;

                                import be.appify.prefab.core.view.ViewAssembler;
                                import be.appify.prefab.core.view.ViewContext;
                                import java.util.List;
                                import org.springframework.stereotype.Component;

                                @Component
                                public class ItemSummaryAssembler implements ViewAssembler<Item, ItemSummary> {
                                    public List<ItemSummary> assemble(List<Item> items, ViewContext context) {
                                        return items.stream().map(item -> new ItemSummary(item.label())).toList();
                                    }
                                }
                                """, "test.viewassembler.ItemSummaryAssembler"));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("test.viewassembler.application.ItemSummaryService")
                .contentsAsUtf8String()
                .contains("assembler.assemble(page.getContent()");
        assertThat(compilation)
                .generatedSourceFile("test.viewassembler.application.ItemSummaryService")
                .contentsAsUtf8String()
                .contains("ViewContext.of(principal, tenantContextProvider.currentTenantId().orElse(null))");
        assertThat(compilation)
                .generatedSourceFile("test.viewassembler.application.ItemSummaryService")
                .contentsAsUtf8String()
                .contains("page.getTotalElements()");
    }

    @Test
    void suggestsTheClosestAggregateFieldForAnUnknownViewField() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        sourceOf("""
                                package test.viewtypo;

                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.operation.GetList;
                                import org.springframework.data.annotation.Id;

                                @Aggregate
                                @GetList
                                public record Item(@Id String id, int count) {}
                                """, "test.viewtypo.Item"),
                        sourceOf("""
                                package test.viewtypo;

                                import be.appify.prefab.core.annotations.operation.GetList;
                                import be.appify.prefab.core.annotations.operation.ViewOf;

                                @ViewOf(Item.class)
                                @GetList
                                public record ItemSummary(int cuont) {}
                                """, "test.viewtypo.ItemSummary"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("no aggregate field named 'cuont'). Did you mean 'count'?");
    }

    @Test
    void reportsUnknownAndMismatchedFieldsWithoutAMapper() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        sourceOf("""
                                package test.viewinvalid;

                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.operation.GetList;
                                import org.springframework.data.annotation.Id;

                                @Aggregate
                                @GetList
                                public record Item(@Id String id, int count) {}
                                """, "test.viewinvalid.Item"),
                        sourceOf("""
                                package test.viewinvalid;

                                import be.appify.prefab.core.annotations.operation.GetList;
                                import be.appify.prefab.core.annotations.operation.ViewOf;

                                @ViewOf(Item.class)
                                @GetList
                                public record ItemSummary(String missing, String count) {}
                                """, "test.viewinvalid.ItemSummary"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("no aggregate field named 'missing'). Valid names: 'id', 'count'.");
        assertThat(compilation).hadErrorContaining("aggregate field type int does not match view field type String");
        assertThat(compilation).hadErrorContaining("ViewAssembler<Item, ItemSummary>");
    }

    @Test
    void internalAggregateKeepsServiceOperationsButSuppressesHttpExposure() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("""
                        package test.internal;

                        import be.appify.prefab.core.annotations.Aggregate;
                        import be.appify.prefab.core.annotations.Exposure;
                        import be.appify.prefab.core.annotations.operation.Autocomplete;
                        import be.appify.prefab.core.annotations.operation.GetById;
                        import be.appify.prefab.core.annotations.operation.GetList;
                        import org.springframework.data.annotation.Id;

                        @Aggregate(exposure = Exposure.INTERNAL)
                        @GetById
                        @GetList
                        public record Item(@Id String id, @Autocomplete String name) {}
                        """, "test.internal.Item"));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("test.internal.application.ItemService")
                .contentsAsUtf8String()
                .contains("getById(String id)");
        assertThat(compilation)
                .generatedSourceFile("test.internal.application.ItemService")
                .contentsAsUtf8String()
                .contains("getList(Pageable requested)");
        org.assertj.core.api.Assertions.assertThat(
                compilation.generatedSourceFile("test.internal.infrastructure.http.ItemController")).isEmpty();
        org.assertj.core.api.Assertions.assertThat(
                compilation.generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT, "test/internal/ItemClient.java"))
                .isEmpty();
    }

    @Test
    void operationExposureOverridesInternalAggregateDefault() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("""
                        package test.internaloverride;

                        import be.appify.prefab.core.annotations.Aggregate;
                        import be.appify.prefab.core.annotations.Exposure;
                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.annotations.operation.GetById;
                        import org.springframework.data.annotation.Id;

                        @Aggregate(exposure = Exposure.INTERNAL)
                        @GetById(exposure = Exposure.PUBLIC)
                        public record Item(@Id String id, String name) {
                            @Create(exposure = Exposure.PUBLIC)
                            public Item(String name) { this("generated", name); }
                        }
                        """, "test.internaloverride.Item"));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("test.internaloverride.infrastructure.http.ItemController")
                .contentsAsUtf8String()
                .contains("getById(");
        assertThat(compilation)
                .generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT, "test/internaloverride/ItemClient.java")
                .contentsAsUtf8String()
                .contains("getItemById(");
        assertThat(compilation)
                .generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT, "test/internaloverride/ItemClient.java")
                .contentsAsUtf8String()
                .contains("createItem(");
    }

    @Test
    void generatesEndpointsOnlyForAnnotatedViewCommandMethods() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        sourceOf("""
                                package test.viewcommands;

                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.Exposure;
                                import org.springframework.data.annotation.Id;

                                @Aggregate(exposure = Exposure.INTERNAL)
                                public record Item(@Id String id, String name) {}
                                """, "test.viewcommands.Item"),
                        sourceOf("""
                                package test.viewcommands;

                                import be.appify.prefab.core.annotations.operation.Create;
                                import be.appify.prefab.core.annotations.operation.Delete;
                                import be.appify.prefab.core.view.ViewCommands;
                                import org.springframework.stereotype.Component;

                                @Component
                                public class ItemEditor implements ViewCommands<Item> {
                                    @Create
                                    public Item create(String name) {
                                        return new Item("new", name);
                                    }

                                    @Delete
                                    public void delete(String id) {}

                                    public void internalHelper() {}
                                }
                                """, "test.viewcommands.ItemEditor"));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("test.viewcommands.application.ItemEditorService")
                .contentsAsUtf8String()
                .contains("commands.create(name)");
        assertThat(compilation)
                .generatedSourceFile("test.viewcommands.application.ItemEditorService")
                .contentsAsUtf8String()
                .contains("commands.delete(id)");
        assertThat(compilation)
                .generatedSourceFile("test.viewcommands.infrastructure.http.ItemEditorController")
                .contentsAsUtf8String()
                .contains("create(");
        assertThat(compilation)
                .generatedSourceFile("test.viewcommands.infrastructure.http.ItemEditorController")
                .contentsAsUtf8String()
                .contains("delete(");
        assertThat(compilation)
                .generatedSourceFile("test.viewcommands.infrastructure.http.ItemEditorController")
                .contentsAsUtf8String()
                .doesNotContain("internalHelper(");
        assertThat(compilation)
                .generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT, "test/viewcommands/ItemEditorClient.java")
                .contentsAsUtf8String()
                .contains("create(String name)");
    }

    @Test
    void commandControllerOnlyValidatesAndExposesSelectedOperations() {
        var compilation = javac().withProcessors(new PrefabProcessor())
                .withOptions("-Aprefab.frontend.rest.default=explicit")
                .compile(sourceOf("""
                        package test.selectedcommand;
                        import be.appify.prefab.core.annotations.Aggregate;
                        import org.springframework.data.annotation.Id;
                        @Aggregate
                        public record Item(@Id String id) {}
                        """, "test.selectedcommand.Item"),
                        sourceOf("""
                        package test.selectedcommand;
                        import be.appify.prefab.core.annotations.Frontend;
                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.annotations.operation.Delete;
                        import be.appify.prefab.core.view.ViewCommands;
                        public class ItemEditor implements ViewCommands<Item> {
                            @Delete(frontends = Frontend.REST)
                            public void delete(String id) {}
                            @Create
                            public void internal(String one, String two) {}
                        }
                        """, "test.selectedcommand.ItemEditor"));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.selectedcommand.application.ItemEditorService")
                .contentsAsUtf8String().contains("internal(String one, String two)");
        assertThat(compilation).generatedSourceFile("test.selectedcommand.infrastructure.http.ItemEditorController")
                .contentsAsUtf8String().contains("delete(");
        assertThat(compilation).generatedSourceFile("test.selectedcommand.infrastructure.http.ItemEditorController")
                .contentsAsUtf8String().doesNotContain("internal(");
        assertThat(compilation).generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT,
                        "test/selectedcommand/ItemEditorClient.java")
                .contentsAsUtf8String().doesNotContain("internal(");
    }

    @Test
    void restRejectsUnsupportedViewCommandBodies() {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                sourceOf("""
                        package test.invalidcommand;
                        import be.appify.prefab.core.annotations.Aggregate;
                        import org.springframework.data.annotation.Id;
                        @Aggregate
                        public record Item(@Id String id) {}
                        """, "test.invalidcommand.Item"),
                sourceOf("""
                        package test.invalidcommand;
                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.view.ViewCommands;
                        public class ItemEditor implements ViewCommands<Item> {
                            @Create
                            public void create(String one, String two) {}
                        }
                        """, "test.invalidcommand.ItemEditor"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("at most one body parameter is supported");
    }

    @Test
    void restRejectsDuplicateExposedViewCommandMappings() {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                sourceOf("""
                        package test.duplicatemapping;
                        import be.appify.prefab.core.annotations.Aggregate;
                        import org.springframework.data.annotation.Id;
                        @Aggregate
                        public record Item(@Id String id) {}
                        """, "test.duplicatemapping.Item"),
                sourceOf("""
                        package test.duplicatemapping;
                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.view.ViewCommands;
                        public class ItemEditor implements ViewCommands<Item> {
                            @Create
                            public void first(String value) {}
                            @Create
                            public void second(String value) {}
                        }
                        """, "test.duplicatemapping.ItemEditor"));

        assertThat(compilation).failed();
        assertThat(compilation).hadErrorContaining("multiple command methods share HTTP method and path");
    }

    @Test
    void viewCommandUsesRestOverrideForPathAndBodyBinding() {
        var compilation = javac().withProcessors(new PrefabProcessor()).compile(
                sourceOf("""
                        package test.commandroute;
                        import be.appify.prefab.core.annotations.Aggregate;
                        import org.springframework.data.annotation.Id;
                        @Aggregate
                        public record Item(@Id String id) {}
                        """, "test.commandroute.Item"),
                sourceOf("""
                        package test.commandroute;
                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.annotations.rest.RestEndpoint;
                        import be.appify.prefab.core.view.ViewCommands;
                        public class ItemEditor implements ViewCommands<Item> {
                            public record Input(String name) {}
                            @Create
                            @RestEndpoint(operation = Create.class, path = "/{region}")
                            public void create(String region, Input input) {}
                        }
                        """, "test.commandroute.ItemEditor"));

        assertThat(compilation).succeeded();
        assertThat(compilation).generatedSourceFile("test.commandroute.infrastructure.http.ItemEditorController")
                .contentsAsUtf8String().contains("@PathVariable(\"region\")");
        assertThat(compilation).generatedSourceFile("test.commandroute.infrastructure.http.ItemEditorController")
                .contentsAsUtf8String().contains("String region");
        assertThat(compilation).generatedSourceFile("test.commandroute.infrastructure.http.ItemEditorController")
                .contentsAsUtf8String().contains("@RequestBody @Valid ItemEditor.Input input");
        assertThat(compilation).generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT,
                        "test/commandroute/ItemEditorClient.java")
                .contentsAsUtf8String().contains("/item-editors/{region}\", region");
    }

    @Test
    void supportsSeveralViewsAndConstructorOrFactoryMapping() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        sourceOf("""
                                package test.multiview;

                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.Exposure;
                                import be.appify.prefab.core.annotations.operation.GetById;
                                import org.springframework.data.annotation.Id;

                                @Aggregate(exposure = Exposure.INTERNAL)
                                @GetById
                                public record Item(@Id String id, String label) {}
                                """, "test.multiview.Item"),
                        sourceOf("""
                                package test.multiview;

                                import be.appify.prefab.core.annotations.operation.GetById;
                                import be.appify.prefab.core.annotations.operation.ViewOf;

                                @ViewOf(Item.class)
                                @GetById
                                public record ItemLabel(String display) {
                                    public ItemLabel(Item item) { this(item.label()); }
                                }
                                """, "test.multiview.ItemLabel"),
                        sourceOf("""
                                package test.multiview;

                                import be.appify.prefab.core.annotations.operation.GetById;
                                import be.appify.prefab.core.annotations.operation.ViewOf;

                                @ViewOf(Item.class)
                                @GetById
                                public record ItemTitle(String title) {
                                    public static ItemTitle from(Item item) { return new ItemTitle(item.label()); }
                                }
                                """, "test.multiview.ItemTitle"));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("test.multiview.application.ItemLabelService")
                .contentsAsUtf8String()
                .contains("return new ItemLabel(aggregate)");
        assertThat(compilation)
                .generatedSourceFile("test.multiview.application.ItemTitleService")
                .contentsAsUtf8String()
                .contains("return ItemTitle.from(aggregate)");
        org.assertj.core.api.Assertions.assertThat(
                compilation.generatedSourceFile("test.multiview.infrastructure.http.ItemController")).isEmpty();
    }

    @Test
    void viewOverInternalAggregateUsesItsOwnEndpointSecurity() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        sourceOf("""
                                package test.internalview;

                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.Exposure;
                                import be.appify.prefab.core.annotations.operation.GetList;
                                import org.springframework.data.annotation.Id;

                                @Aggregate(exposure = Exposure.INTERNAL)
                                @GetList(exposure = Exposure.INTERNAL)
                                public record Item(@Id String id, String label) {}
                                """, "test.internalview.Item"),
                        sourceOf("""
                                package test.internalview;

                                import be.appify.prefab.core.annotations.operation.GetList;
                                import be.appify.prefab.core.annotations.operation.Security;
                                import be.appify.prefab.core.annotations.operation.ViewOf;

                                @ViewOf(Item.class)
                                @GetList(security = @Security(role = "DASHBOARD"))
                                public record ItemDashboard(String label) {}
                                """, "test.internalview.ItemDashboard"));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("test.internalview.infrastructure.http.ItemDashboardController")
                .contentsAsUtf8String()
                .contains("hasRole('DASHBOARD')");
    }

    @Test
    void createFormDelegatesThroughItsGeneratedRequestMapper() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(
                        sourceOf("""
                                package test.viewform;

                                import be.appify.prefab.core.annotations.Aggregate;
                                import be.appify.prefab.core.annotations.operation.Create;
                                import org.springframework.data.annotation.Id;
                                import org.springframework.data.annotation.Version;

                                @Aggregate
                                public record Item(@Id String id, @Version long version, String name) {
                                    @Create
                                    public Item(String name) { this("generated", 0L, name); }
                                }
                                """, "test.viewform.Item"),
                        sourceOf("""
                                package test.viewform;

                                import be.appify.prefab.core.annotations.operation.Create;
                                import be.appify.prefab.core.annotations.operation.ViewOf;
                                import test.viewform.application.CreateItemRequest;

                                @ViewOf(Item.class)
                                @Create
                                public record ItemForm(String name) {
                                    public CreateItemRequest toRequest() { return new CreateItemRequest(name); }
                                }
                                """, "test.viewform.ItemForm"));

        assertThat(compilation).succeeded();
        assertThat(compilation)
                .generatedSourceFile("test.viewform.application.ItemFormService")
                .contentsAsUtf8String()
                .contains("aggregateService.create(form.toRequest())");
        assertThat(compilation)
                .generatedSourceFile("test.viewform.infrastructure.http.ItemFormController")
                .contentsAsUtf8String()
                .contains("service.create(form)");
        assertThat(compilation)
                .generatedFile(javax.tools.StandardLocation.CLASS_OUTPUT, "test/viewform/ItemFormClient.java")
                .contentsAsUtf8String()
                .contains("jsonMapper.writeValueAsString(form)");
    }

    private static JavaFileObject sourceOf(String sourceCode, String fileName) {
        return JavaFileObjects.forSourceString(fileName, sourceCode);
    }
}
