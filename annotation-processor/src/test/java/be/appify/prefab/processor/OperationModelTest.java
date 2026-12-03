package be.appify.prefab.processor;

import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.annotations.operation.Filter;
import be.appify.prefab.core.annotations.operation.MatchStrategy;
import be.appify.prefab.core.annotations.operation.ScanMode;
import be.appify.prefab.processor.frontend.CapturingFrontend;
import be.appify.prefab.processor.frontend.FrontendPolicy;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.ParameterRole;
import be.appify.prefab.processor.operation.ResultKind;
import be.appify.prefab.processor.operation.ServiceParameter;
import be.appify.prefab.processor.operation.SortSpec;
import be.appify.prefab.processor.operation.ViewOperations;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.TypeName;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.JavaFileObject;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;
import static org.assertj.core.api.Assertions.assertThat;

class OperationModelTest {

    private static CapturingFrontend compile(JavaFileObject... sources) {
        return compile(FrontendPolicy.EXPLICIT, sources);
    }

    private static CapturingFrontend compile(FrontendPolicy policy, JavaFileObject... sources) {
        var frontend = new CapturingFrontend(Frontend.MCP, policy);
        var compilation = javac().withProcessors(FrontendTestProcessors.with(frontend)).compile(sources);
        assertThat(compilation).succeeded();
        return frontend;
    }

    private static <T extends Operation> T only(AggregateOperations model, Class<T> kind) {
        assertThat(model.operationsOf(kind)).hasSize(1);
        return model.operationsOf(kind).getFirst();
    }

    private static List<String> names(ServiceParameter... parameters) {
        return Stream.of(parameters).map(ServiceParameter::name).toList();
    }

    private static JavaFileObject inline(String name, String source) {
        return com.google.testing.compile.JavaFileObjects.forSourceString(name, source);
    }

    @Test
    void describesEveryOperationOfAnAggregate() {
        var model = compile(inline("ops.Todo", """
                package ops;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Computed;
                import be.appify.prefab.core.annotations.Doc;
                import be.appify.prefab.core.annotations.Example;
                import be.appify.prefab.core.annotations.Exposure;
                import be.appify.prefab.core.annotations.Frontend;
                import be.appify.prefab.core.annotations.Omit;
                import be.appify.prefab.core.annotations.operation.Autocomplete;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Delete;
                import be.appify.prefab.core.annotations.operation.Filter;
                import be.appify.prefab.core.annotations.operation.GetById;
                import be.appify.prefab.core.annotations.operation.GetList;
                import be.appify.prefab.core.annotations.operation.Security;
                import be.appify.prefab.core.annotations.operation.ServiceKey;
                import be.appify.prefab.core.annotations.operation.SortOrder;
                import be.appify.prefab.core.annotations.operation.Update;
                import jakarta.validation.constraints.NotNull;
                import java.util.UUID;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate(frontends = Frontend.REST)
                @GetById
                @GetList(sorted = @SortOrder(property = "title", direction = SortOrder.Direction.DESCENDING),
                        security = @Security(enabled = false))
                @Delete(security = @Security(role = "ADMIN"))
                public record Todo(
                        @Id String id,
                        @Version long version,
                        @Doc("What to do") @Example("Buy milk") @Filter String title,
                        @Omit String secret,
                        @Autocomplete String tag) {

                    @Create(frontends = {Frontend.REST, Frontend.MCP})
                    public Todo(@NotNull @Doc("What to do") String title, String tag) {
                        this(UUID.randomUUID().toString(), 0L, title, "s3cret", tag);
                    }

                    @Update(security = @Security(authority = "SCOPE_todo.write"), frontends = Frontend.MCP)
                    public Todo rename(@NotNull String title) {
                        return new Todo(id, version, title, secret, tag);
                    }

                    @be.appify.prefab.core.annotations.rest.RestEndpoint(
                            operation = Update.class, path = "/{note}")
                    @Update(exposure = Exposure.INTERNAL)
                    public Todo annotate(@ServiceKey String note, String text) {
                        return this;
                    }

                    @Computed
                    public String label() {
                        return title;
                    }
                }
                """)).modelOf("Todo");

        assertThat(model.operations().stream().map(Operation::name))
                .containsExactly("create", "getById", "getList", "rename", "annotate", "delete", "autocompleteByTag");
        assertThat(model.frontends()).containsExactly("rest");
        assertThat(model.parent()).isEmpty();
        assertThat(model.tenantField()).isEmpty();
        assertThat(model.shape().type()).isEqualTo(ClassName.get("ops", "Todo"));
        assertThat(model.shape().fields()).extracting("name")
                .containsExactly("id", "version", "title", "secret", "tag");
        assertThat(model.shape().responseFields()).extracting("name")
                .containsExactly("id", "version", "title", "tag", "label");
        assertThat(model.shape().responseFields().get(2).doc()).contains("What to do");
        assertThat(model.shape().idField()).contains("id");
        assertThat(model.shape().asyncCommit()).isFalse();

        var create = only(model, Operation.Create.class);
        assertThat(create.service().service()).isEqualTo("TodoService");
        assertThat(create.service().method()).isEqualTo("create");
        assertThat(create.service().parameters()).extracting(ServiceParameter::role)
                .containsExactly(ParameterRole.REQUEST);
        assertThat(create.input().type()).contains(ClassName.get("ops.application", "CreateTodoRequest"));
        assertThat(create.input().fields()).extracting("name").containsExactly("title", "tag");
        var title = create.input().fields().getFirst();
        assertThat(title.doc()).contains("What to do");
        assertThat(title.constraints()).hasSize(1);
        assertThat(title.constraints().getFirst().toString()).contains("NotNull");
        assertThat(create.result().kind()).isEqualTo(ResultKind.ID);
        assertThat(create.frontends()).containsExactlyInAnyOrder("rest", "mcp");
        assertThat(create.access().describe()).isEqualTo("authenticated");
        assertThat(create.exposure()).isEqualTo(Exposure.PUBLIC);

        var getById = only(model, Operation.GetById.class);
        assertThat(getById.service().method()).isEqualTo("getById");
        assertThat(getById.service().parametersWith(ParameterRole.ID)).hasSize(1);
        assertThat(getById.result().kind()).isEqualTo(ResultKind.AGGREGATE);
        assertThat(getById.result().optional()).isTrue();
        assertThat(getById.result().fields()).extracting("name")
                .as("omitted fields never reach a frontend; computed values do")
                .containsExactly("id", "version", "title", "tag", "label");
        assertThat(getById.result().fields().get(2).doc()).contains("What to do");
        assertThat(getById.result().fields().get(2).example()).contains("Buy milk");

        var list = only(model, Operation.GetList.class);
        assertThat(list.service().method()).isEqualTo("getList");
        assertThat(list.service().parametersWith(ParameterRole.QUERY).getFirst().type())
                .isEqualTo(ClassName.get("ops.application", "TodoQuery"));
        assertThat(list.filters()).hasSize(1);
        assertThat(list.filters().getFirst().name()).isEqualTo("title");
        assertThat(list.filters().getFirst().operator()).isEqualTo(Filter.Operator.CONTAINS);
        assertThat(list.defaultSort()).containsExactly(new SortSpec("title", true));
        assertThat(list.access().secured()).isFalse();
        assertThat(list.result().kind()).isEqualTo(ResultKind.PAGE);

        var rename = model.operationsOf(Operation.Update.class).getFirst();
        assertThat(rename.command()).isEqualTo("rename");
        assertThat(rename.access().authority()).isEqualTo("SCOPE_todo.write");
        assertThat(rename.frontends()).containsExactly("mcp");
        assertThat(rename.service().parameters()).extracting(ServiceParameter::role)
                .containsExactly(ParameterRole.ID, ParameterRole.REQUEST);
        assertThat(rename.input().type()).contains(ClassName.get("ops.application", "TodoRenameRequest"));
        assertThat(rename.result().optional()).isTrue();

        var annotate = model.operationsOf(Operation.Update.class).get(1);
        assertThat(annotate.exposure()).isEqualTo(Exposure.INTERNAL);
        assertThat(annotate.service().parameters()).extracting(ServiceParameter::role)
                .containsExactly(ParameterRole.ID, ParameterRole.KEY, ParameterRole.REQUEST);
        assertThat(names(annotate.service().parameters().toArray(ServiceParameter[]::new)))
                .containsExactly("id", "note", "request");
        assertThat(annotate.input().fields()).extracting("name").containsExactly("text");

        var delete = only(model, Operation.Delete.class);
        assertThat(delete.access().role()).isEqualTo("ADMIN");
        assertThat(delete.command()).isEmpty();
        assertThat(delete.result().kind()).isEqualTo(ResultKind.NONE);

        var autocomplete = only(model, Operation.Autocomplete.class);
        assertThat(autocomplete.field()).isEqualTo("tag");
        assertThat(autocomplete.scanMode()).isEqualTo(ScanMode.PREFIX);
        assertThat(autocomplete.matchStrategy()).isEqualTo(MatchStrategy.IGNORE_CASE);
        assertThat(autocomplete.limit()).isEqualTo(20);
        assertThat(autocomplete.service().method()).isEqualTo("autocompleteByTag");
        assertThat(autocomplete.service().parameters()).extracting(ServiceParameter::role)
                .containsExactly(ParameterRole.FILTER, ParameterRole.PAGE, ParameterRole.PAGE);
        assertThat(autocomplete.result().kind()).isEqualTo(ResultKind.AUTOCOMPLETE);
    }

    @Test
    void scopesOperationsOfAChildAggregateByItsParent() {
        var frontend = compile(
                sourceOf("rest/childscope/source/Project.java"),
                sourceOf("rest/childscope/source/Task.java"));
        var task = frontend.modelOf("Task");

        assertThat(task.parent()).hasValueSatisfying(parent -> {
            assertThat(parent.field()).isEqualTo("project");
            assertThat(parent.idParameter()).isEqualTo("projectId");
            assertThat(parent.pathVariable()).isEqualTo("projectId");
            assertThat(parent.plural()).isEqualTo("Projects");
            assertThat(parent.type()).isEqualTo(ClassName.get("rest.childscope", "Project"));
        });
        var create = only(task, Operation.Create.class);
        assertThat(create.service().parameters()).extracting(ServiceParameter::role)
                .containsExactly(ParameterRole.PARENT_ID, ParameterRole.REQUEST);
        assertThat(create.input().fields()).extracting("name").containsExactly("title");
    }

    @Test
    void takesPathVariablesAsKeysOfTheService() {
        var subscription = compile(sourceOf("rest/pathvariable/source/Subscription.java")).modelOf("Subscription");

        var create = only(subscription, Operation.Create.class);
        assertThat(create.service().parametersWith(ParameterRole.KEY)).extracting(ServiceParameter::name)
                .containsExactly("plan");
        assertThat(create.input().fields()).extracting("name").containsExactly("email");
        var update = only(subscription, Operation.Update.class);
        assertThat(update.service().parameters()).extracting(ServiceParameter::role)
                .containsExactly(ParameterRole.ID, ParameterRole.KEY, ParameterRole.REQUEST);
        assertThat(update.service().parametersWith(ParameterRole.KEY)).extracting(ServiceParameter::name)
                .containsExactly("section");
    }

    @Test
    void describesBinaryUploadsAndDownloads() {
        var document = compile(sourceOf("rest/createbinary/source/Document.java")).modelOf("Document");

        var create = only(document, Operation.Create.class);
        var file = create.input().fields().get(1);
        assertThat(file.name()).isEqualTo("file");
        assertThat(file.constraints()).extracting(Object::toString)
                .anyMatch(constraint -> constraint.contains("ContentType"))
                .anyMatch(constraint -> constraint.contains("FileSize"));
        var download = only(document, Operation.Download.class);
        assertThat(download.field()).isEqualTo("file");
        assertThat(download.name()).isEqualTo("downloadFile");
        assertThat(download.result().kind()).isEqualTo(ResultKind.BINARY);
        assertThat(download.service().method()).isEqualTo("getById");
    }

    @Test
    void describesPullAndPushStreams() {
        var pull = compile(sourceOf("stream/pull/source/Session.java")).modelOf("Session");
        var push = compile(sourceOf("stream/push/source/ChatSession.java"),
                sourceOf("stream/push/source/TokenEmitted.java")).modelOf("ChatSession");

        var pulled = only(pull, Operation.Streaming.class);
        assertThat(pulled.mode()).isEqualTo(Operation.Streaming.StreamMode.PULL);
        assertThat(pulled.method()).isEqualTo("streamTokens");
        assertThat(pulled.event()).isEqualTo("token");
        assertThat(pulled.publisher()).isEmpty();
        assertThat(pulled.result().kind()).isEqualTo(ResultKind.STREAM);
        assertThat(pulled.result().type()).contains(TypeName.get(String.class));

        var pushed = only(push, Operation.Streaming.class);
        assertThat(pushed.mode()).isEqualTo(Operation.Streaming.StreamMode.PUSH);
        assertThat(pushed.terminal()).isEqualTo("done");
        assertThat(pushed.publisher()).contains(ClassName.get("stream.push.application", "ChatSessionStreamPublisher"));
        assertThat(pushed.result().type()).contains(ClassName.get("stream.push", "TokenEmitted"));
    }

    @Test
    void describesAsyncCommands() {
        var order = compile(sourceOf("rest/asynccreate/source/Order.java")).modelOf("Order");
        var shipped = compile(sourceOf("rest/asyncupdate/source/Order.java")).modelOf("Order");

        var create = only(order, Operation.AsyncCreate.class);
        assertThat(create.result().kind()).isEqualTo(ResultKind.ACCEPTED);
        assertThat(order.operationsOf(Operation.Create.class)).isEmpty();
        var update = only(shipped, Operation.AsyncUpdate.class);
        assertThat(update.command()).isEqualTo("ship");
        assertThat(update.input().fields()).extracting("name").containsExactly("trackingCode");
        assertThat(update.result().kind()).isEqualTo(ResultKind.AGGREGATE);
    }

    @Test
    void pairsACreateWithAnUpdateOnTheSamePath() {
        var product = compile(sourceOf("rest/createorupdate/source/Product.java")).modelOf("Product");

        var create = only(product, Operation.Create.class);
        assertThat(create.lookupKey()).isPresent();
        assertThat(create.service().parametersWith(ParameterRole.KEY)).extracting(ServiceParameter::name)
                .contains(create.lookupKey().orElseThrow());
        assertThat(product.operationsOf(Operation.Update.class))
                .as("the paired update is served by the create-or-update service method")
                .isEmpty();
    }

    @Test
    void describesPolymorphicAggregatesPerSubtype() {
        var shape = compile(sourceOf("rest/polymorphic/source/Shape.java")).modelOf("Shape");

        assertThat(shape.isPolymorphic()).isTrue();
        assertThat(shape.subtypes()).containsExactly(
                ClassName.get("rest.polymorphic", "Shape.Circle"), ClassName.get("rest.polymorphic", "Shape.Rectangle"));
        assertThat(shape.shape().subtypes()).extracting(subtype -> subtype.type().canonicalName())
                .containsExactly("rest.polymorphic.Shape.Circle", "rest.polymorphic.Shape.Rectangle");
        assertThat(shape.shape().subtypes().getFirst().idField()).contains("id");
        assertThat(shape.operationsOf(Operation.Create.class))
                .extracting(operation -> operation.service().method())
                .containsExactly("createCircle", "createRectangle");
        assertThat(shape.operationsOf(Operation.Create.class)).extracting(Operation.Create::subtype)
                .allSatisfy(subtype -> assertThat(subtype).isPresent());
        assertThat(shape.operationsOf(Operation.Create.class))
                .extracting(operation -> operation.service().parametersWith(ParameterRole.REQUEST).getFirst().type())
                .containsExactly(
                        ClassName.get("rest.polymorphic.application", "CreateShapeRequest", "CreateCircleRequest"),
                        ClassName.get("rest.polymorphic.application", "CreateShapeRequest", "CreateRectangleRequest"));
        assertThat(shape.operationsOf(Operation.Create.class))
                .extracting(operation -> operation.input().type().orElseThrow())
                .containsExactly(
                        ClassName.get("rest.polymorphic.application", "CreateShapeRequest", "CreateCircleRequest"),
                        ClassName.get("rest.polymorphic.application", "CreateShapeRequest", "CreateRectangleRequest"));
        assertThat(only(shape, Operation.GetById.class).result().kind()).isEqualTo(ResultKind.AGGREGATE);
        assertThat(only(shape, Operation.GetList.class).result().kind()).isEqualTo(ResultKind.PAGE);
        assertThat(only(shape, Operation.Delete.class).service().method()).isEqualTo("delete");
    }

    @Test
    void polymorphicUpdatesBindToSubtypeServiceMethods() {
        var model = compile(inline("ops.Shape", """
                package ops;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.RequestGroup;
                import be.appify.prefab.core.annotations.operation.Update;
                import org.springframework.data.annotation.Id;

                @Aggregate
                public sealed interface Shape permits Shape.Circle, Shape.Rectangle {
                    record Circle(@Id String id, double size) implements Shape {
                        @RequestGroup("resize") @Update public Circle resize(double size) { return new Circle(id, size); }
                    }
                    record Rectangle(@Id String id, double size) implements Shape {
                        @RequestGroup("resize") @Update public Rectangle resize(double size) { return new Rectangle(id, size); }
                    }
                }
                """)).modelOf("Shape");

        assertThat(model.operationsOf(Operation.Update.class))
                .extracting(operation -> operation.service().method())
                .containsExactly("circleResize", "rectangleResize");
    }

    @Test
    void polymorphicCreatesDescribeSeparateAndBodylessServiceInputs() {
        var model = compile(inline("ops.Shape", """
                package ops;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.RequestGroup;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import org.springframework.data.annotation.Id;

                @Aggregate
                public sealed interface Shape permits Shape.Circle, Shape.Rectangle, Shape.Point {
                    record Circle(@Id String id, double size) implements Shape {
                        @RequestGroup("create") @Create public Circle(double size) { this("circle", size); }
                    }
                    record Rectangle(@Id String id, double size) implements Shape {
                        @Create @RestEndpoint(operation = Create.class, path = "/rectangles")
                        public Rectangle(double size) { this("rectangle", size); }
                    }
                    record Point(@Id String id) implements Shape {
                        @RequestGroup("create") @Create public Point() { this("point"); }
                    }
                }
                """)).modelOf("Shape");

        var creates = model.operationsOf(Operation.Create.class);
        assertThat(creates).hasSize(3);
        assertThat(creates.get(0).input().type())
                .contains(ClassName.get("ops.application", "CreateShapeRequest", "CreateCircleRequest"));
        assertThat(creates.get(1).input().type())
                .contains(ClassName.get("ops.application", "CreateRectangleRequest"));
        assertThat(creates.get(2).input().type()).isEmpty();
        assertThat(creates.get(2).service().parameters()).isEmpty();
    }

    @Test
    void tracksTheTenantFieldOfAnAggregate() {
        var invoice = compile(inline("tenant.Invoice", """
                package tenant;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.TenantId;
                import be.appify.prefab.core.annotations.operation.GetById;
                import org.springframework.data.annotation.Id;

                @Aggregate
                @GetById
                public record Invoice(@Id String id, @TenantId String tenant) {}
                """)).modelOf("Invoice");

        assertThat(invoice.tenantField()).contains("tenant");
    }

    @Test
    void describesViewsAndTheirCommands() {
        var frontend = compile(FrontendPolicy.ALL_PUBLIC,
                inline("viewops.Item", """
                        package viewops;

                        import be.appify.prefab.core.annotations.Aggregate;
                        import be.appify.prefab.core.annotations.operation.Filter;
                        import be.appify.prefab.core.annotations.operation.GetById;
                        import be.appify.prefab.core.annotations.operation.GetList;
                        import org.springframework.data.annotation.Id;
                        import org.springframework.data.annotation.Version;

                        @Aggregate
                        @GetById
                        @GetList
                        public record Item(@Id String id, @Version long version, @Filter String name) {}
                        """),
                inline("viewops.ItemSummary", """
                        package viewops;

                        import be.appify.prefab.core.annotations.operation.GetById;
                        import be.appify.prefab.core.annotations.operation.GetList;
                        import be.appify.prefab.core.annotations.operation.ViewOf;

                        @ViewOf(Item.class)
                        @GetById
                        @GetList
                        public record ItemSummary(String name) {}
                        """),
                inline("viewops.ItemEditor", """
                        package viewops;

                        import be.appify.prefab.core.annotations.operation.Create;
                        import be.appify.prefab.core.annotations.operation.Delete;
                        import be.appify.prefab.core.annotations.operation.Update;
                        import be.appify.prefab.core.view.ViewCommands;
                        import org.springframework.stereotype.Component;

                        @Component
                        public class ItemEditor implements ViewCommands<Item> {
                            @Create
                            public Item create(String name) {
                                return new Item("new", 0L, name);
                            }

                            @be.appify.prefab.core.annotations.rest.RestEndpoint(
                                    operation = Update.class, path = "/rename")
                            @Update
                            public void rename(String id, String name) {}

                            @Delete
                            public void delete(String id) {}
                        }
                        """));

        var summary = frontend.views().stream()
                .filter(view -> view.type().simpleName().equals("ItemSummary")).findFirst().orElseThrow();
        assertThat(summary.aggregate()).isEqualTo(ClassName.get("viewops", "Item"));
        var byId = summary.operations().stream().map(Operation.ViewQuery.class::cast)
                .filter(query -> query.mode() == Operation.ViewQuery.ViewMode.BY_ID).findFirst().orElseThrow();
        assertThat(byId.service().service()).isEqualTo("ItemSummaryService");
        assertThat(byId.service().parameters()).extracting(ServiceParameter::role)
                .containsExactly(ParameterRole.ID, ParameterRole.PRINCIPAL);
        assertThat(byId.result().kind()).isEqualTo(ResultKind.VIEW);
        assertThat(byId.result().fields()).extracting("name").containsExactly("name");
        var list = summary.operations().stream().map(Operation.ViewQuery.class::cast)
                .filter(query -> query.mode() == Operation.ViewQuery.ViewMode.LIST).findFirst().orElseThrow();
        assertThat(list.service().parameters()).extracting(ServiceParameter::role)
                .containsExactly(ParameterRole.PAGE, ParameterRole.PRINCIPAL, ParameterRole.FILTER);
        assertThat(list.filters()).extracting("name").containsExactly("name");

        var editor = frontend.views().stream()
                .filter(view -> view.type().simpleName().equals("ItemEditor")).findFirst().orElseThrow();
        assertThat(editor.operations()).extracting(Operation::name).containsExactly("create", "rename", "delete");
        var commands = editor.operations().stream().map(Operation.ViewCommand.class::cast).toList();
        assertThat(commands).extracting(Operation.ViewCommand::kind).containsExactly(
                Operation.ViewCommand.CommandKind.CREATE, Operation.ViewCommand.CommandKind.UPDATE,
                Operation.ViewCommand.CommandKind.DELETE);
        assertThat(commands.get(1).service().parameters()).extracting(ServiceParameter::role)
                .containsExactly(ParameterRole.ID, ParameterRole.REQUEST);
        assertThat(commands.get(1).service().service()).isEqualTo("ItemEditorService");
    }

    @Test
    void resolvesInheritedExposureFromTheAggregate() {
        var model = compile(inline("hidden.Secret", """
                package hidden;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Exposure;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.GetById;
                import org.springframework.data.annotation.Id;

                @Aggregate(exposure = Exposure.INTERNAL)
                @GetById(exposure = Exposure.PUBLIC)
                public record Secret(@Id String id, String name) {
                    @Create
                    public Secret(String name) {
                        this("1", name);
                    }
                }
                """)).modelOf("Secret");

        assertThat(only(model, Operation.Create.class).exposure()).isEqualTo(Exposure.INTERNAL);
        assertThat(only(model, Operation.GetById.class).exposure()).isEqualTo(Exposure.PUBLIC);
    }

    @Test
    void viewOperationsKeepTheirCollectionsImmutable() {
        var view = new ViewOperations(ClassName.get("a", "V"), ClassName.get("a", "A"), java.util.Set.of(),
                new java.util.ArrayList<>(), null);

        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class,
                () -> view.operations().add(null));
    }
}
