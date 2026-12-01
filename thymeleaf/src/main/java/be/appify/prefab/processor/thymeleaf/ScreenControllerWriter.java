package be.appify.prefab.processor.thymeleaf;

import be.appify.prefab.core.annotations.rest.Filter;
import be.appify.prefab.core.binary.BinaryControllerUtil;
import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.processor.JavaFileWriter;
import be.appify.prefab.processor.operation.FilterSpec;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.OperationField;
import be.appify.prefab.processor.rest.ControllerUtil;
import be.appify.prefab.thymeleaf.ChildSection;
import be.appify.prefab.thymeleaf.ChildSectionProvider;
import be.appify.prefab.thymeleaf.ChildSections;
import be.appify.prefab.thymeleaf.DetailScreen;
import be.appify.prefab.thymeleaf.FieldType;
import be.appify.prefab.thymeleaf.FilterWidget;
import be.appify.prefab.thymeleaf.FormOption;
import be.appify.prefab.thymeleaf.Forms;
import be.appify.prefab.thymeleaf.ListScreen;
import be.appify.prefab.thymeleaf.NavigationContributor;
import be.appify.prefab.thymeleaf.NavigationEntry;
import be.appify.prefab.thymeleaf.PrefabScreens;
import be.appify.prefab.thymeleaf.ReferenceChoiceProvider;
import be.appify.prefab.thymeleaf.ScreenAuthorization;
import be.appify.prefab.thymeleaf.ScreenColumn;
import be.appify.prefab.thymeleaf.ScreenField;
import be.appify.prefab.thymeleaf.ScreenFilter;
import be.appify.prefab.thymeleaf.ScreenLink;
import be.appify.prefab.thymeleaf.ScreenQuery;
import be.appify.prefab.thymeleaf.ScreenRoute;
import be.appify.prefab.thymeleaf.ScreenRouteProvider;
import be.appify.prefab.thymeleaf.ScreenRow;
import be.appify.prefab.thymeleaf.ScreenTemplateManifest;
import be.appify.prefab.thymeleaf.ScreenTemplateProvider;
import be.appify.prefab.thymeleaf.ScreenViews;
import be.appify.prefab.thymeleaf.Screens;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import com.palantir.javapoet.TypeName;
import com.palantir.javapoet.TypeSpec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Modifier;
import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Writes the thin screen controller of one aggregate or view (decision-017): it binds the request, calls the generated
 * service, and fills the frontend-owned screen model that the shared templates render. No HTML is generated, and no REST
 * type is used.
 */
final class ScreenControllerWriter {
    private static final ClassName PRE_AUTHORIZE =
            ClassName.get("org.springframework.security.access.prepost", "PreAuthorize");
    private static final ClassName FILTER_OPERATOR = ClassName.get(Filter.Operator.class);
    private static final ClassName SET = ClassName.get(Set.class);
    private static final ClassName LIST = ClassName.get(List.class);
    private static final ClassName OPTIONAL = ClassName.get(Optional.class);
    static final String BASE = "base";

    private final ProcessingEnvironment environment;
    private final ScreenModel model;

    ScreenControllerWriter(ProcessingEnvironment environment, ScreenModel model) {
        this.environment = environment;
        this.model = model;
    }

    void write(Screen screen) {
        var controller = screen.controller();
        var type = TypeSpec.classBuilder(controller)
                .addModifiers(Modifier.PUBLIC)
                .addAnnotation(PrefabScreens.class)
                .addAnnotation(AnnotationSpec.builder(RequestMapping.class)
                        .addMember("path", "$S", screen.route()).build());
        var provider = isChildSectionProvider(screen);
        var choices = isReferenceChoiceProvider(screen);
        type.addSuperinterface(ScreenRouteProvider.class);
        type.addSuperinterface(ScreenTemplateProvider.class);
        if (provider) {
            type.addSuperinterface(ChildSectionProvider.class);
        }
        if (inNavigation(screen)) {
            type.addSuperinterface(NavigationContributor.class);
        }
        if (choices) {
            type.addSuperinterface(ReferenceChoiceProvider.class);
        }
        constants(screen).forEach(type::addField);
        type.addField(FieldSpec.builder(screen.service(), "service", Modifier.PRIVATE, Modifier.FINAL).build());
        type.addField(FieldSpec.builder(ScreenViews.class, "views", Modifier.PRIVATE, Modifier.FINAL).build());
        type.addField(FieldSpec.builder(ScreenAuthorization.class, "authorization", Modifier.PRIVATE, Modifier.FINAL).build());
        screen.detail().ifPresent(ignored -> type.addField(
                FieldSpec.builder(ChildSections.class, "children", Modifier.PRIVATE, Modifier.FINAL).build()));
        if (!screen.forms().isEmpty()) {
            type.addField(FieldSpec.builder(Forms.class, "forms", Modifier.PRIVATE, Modifier.FINAL).build());
        }
        type.addMethod(constructor(screen));
        type.addMethod(authorizationMethod());
        type.addMethod(routeMethod(screen));
        type.addMethod(templateManifestMethod(screen));
        if (inNavigation(screen)) {
            type.addMethod(entriesMethod(screen));
        }
        screen.list().ifPresent(operation -> type.addMethod(listHandler(screen, operation)));
        screen.detail().ifPresent(operation -> type.addMethod(detailHandler(screen, operation)));
        screen.downloads().forEach(download -> type.addMethod(downloadHandler(screen, download)));
        screen.forms().forEach(form -> new FormHandlers(model).methods(screen, form).forEach(type::addMethod));
        if (screen.list().isPresent()) {
            type.addMethod(rowMethod(screen));
        }
        if (screen.showsItems()) {
            type.addMethod(fieldsMethod(screen));
            type.addMethod(idMethod(screen));
        }
        if (choices) {
            type.addMethod(targetTypeMethod());
            type.addMethod(choicesMethod(screen));
        }
        if (provider) {
            type.addMethod(parentTypeMethod(screen.parent().orElseThrow().type().canonicalName()));
            type.addMethod(sectionMethod(screen));
        }
        var writer = new JavaFileWriter(environment, "infrastructure.thymeleaf");
        writer.setOriginatingElements(screen.origin());
        writer.writeFile(screen.type().packageName(), controller.simpleName(), type.build());
    }

    // The navigation links to the lists that need no parent, so every top-level aggregate and view with a list
    private static boolean inNavigation(Screen screen) {
        return screen.list().isPresent() && screen.parent().isEmpty();
    }

    // Tells the shell where the screens live, so the breadcrumbs can name each step of a path (also of a child's)
    private static MethodSpec routeMethod(Screen screen) {
        var listAccess = screen.list().map(operation -> operation.access().expression()).orElse("permitAll()");
        var detailAccess = screen.detail().map(operation -> operation.access().expression()).orElse("permitAll()");
        return MethodSpec.methodBuilder("route").addAnnotation(Override.class).addModifiers(Modifier.PUBLIC)
                .returns(ScreenRoute.class)
                .addStatement(
                        "return new $T(ROUTE, $S, $S, $L, $L, $S, $S)", ScreenRoute.class, screen.singular(),
                        screen.plural(), screen.list().isPresent(),
                        screen.detail().isPresent() && screen.idAccessor().isPresent(), listAccess, detailAccess)
                .build();
    }

    private MethodSpec templateManifestMethod(Screen screen) {
        var kinds = new ArrayList<String>();
        screen.list().ifPresent(ignored -> kinds.add("list"));
        screen.detail().ifPresent(ignored -> kinds.add("detail"));
        if (screen.forms().stream().anyMatch(form -> form.request().isPresent())) {
            kinds.add("form");
        }
        if (screen.forms().stream().anyMatch(form -> form.kind() == ScreenForm.Kind.DELETE)) {
            kinds.add("confirm");
        }
        var fields = new LinkedHashMap<String, String>();
        screen.fields().forEach(field -> fields.putIfAbsent(field.name(), model.classification().rawName(field.type())));
        screen.forms().stream().filter(form -> form.request().isPresent())
                .flatMap(form -> form.operation().input().fields().stream())
                .forEach(field -> fields.putIfAbsent(field.name(), model.classification().rawName(field.type())));
        var kindsCode = kinds.stream().map(kind -> CodeBlock.of("$S", kind)).collect(CodeBlock.joining(", "));
        var fieldEntries = fields.entrySet().stream()
                .map(entry -> CodeBlock.of("$T.entry($S, $S)", Map.class, entry.getKey(), entry.getValue()))
                .collect(CodeBlock.joining(", "));
        var requests = screen.forms().stream().filter(form -> form.request().isPresent())
                .map(form -> CodeBlock.of("$T.class", form.request().orElseThrow())).collect(CodeBlock.joining(", "));
        var helpKeys = screen.forms().stream().filter(form -> form.request().isPresent())
                .flatMap(form -> form.operation().input().fields().stream()
                        .filter(field -> field.doc().isPresent())
                        .map(field -> "prefab.%s.%s.help".formatted(screen.type().canonicalName(), field.name())))
                .distinct()
                .map(key -> CodeBlock.of("$S", key))
                .collect(CodeBlock.joining(", "));
        var code = CodeBlock.builder().add(
                "$T.of(SCREEN, $T.of($L), $T.ofEntries($L)",
                ScreenTemplateManifest.class, SET, kindsCode, java.util.Map.class, fieldEntries);
        if (!requests.isEmpty()) {
            code.add(", $L", requests);
        }
        code.add(").withMessageKeys($T.of($L))", SET, helpKeys);
        return MethodSpec.methodBuilder("templateManifest").addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC).returns(ScreenTemplateManifest.class)
                .addStatement("return $L", code.build()).build();
    }

    // The link follows the access rule of the list: a user who may not list the items does not see the link
    private static MethodSpec entriesMethod(Screen screen) {
        var method = MethodSpec.methodBuilder("entries").addAnnotation(Override.class).addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(LIST, ClassName.get(NavigationEntry.class)));
        access(screen.list().orElseThrow()).ifPresent(method::addAnnotation);
        var key = screen.route().substring(screen.route().lastIndexOf('/') + 1);
        var expression = screen.list().orElseThrow().access().expression();
        return method.addStatement(
                "return canAccess($S) ? $T.of($T.of($S, $S, ROUTE)) : $T.of()",
                expression, LIST, NavigationEntry.class, key, screen.plural(), LIST).build();
    }

    // Other aggregates offer this one as the choices of a reference; a child needs its parent to be listed
    private static boolean isReferenceChoiceProvider(Screen screen) {
        return screen.list().filter(Operation.GetList.class::isInstance).isPresent() && screen.parent().isEmpty()
                && screen.itemRoute().isEmpty() && screen.idAccessor().isPresent() && screen.displayField().isPresent();
    }

    private static MethodSpec targetTypeMethod() {
        return MethodSpec.methodBuilder("targetType").addAnnotation(Override.class).addModifiers(Modifier.PUBLIC)
                .returns(String.class).addStatement("return SCREEN").build();
    }

    private MethodSpec choicesMethod(Screen screen) {
        var operation = screen.list().orElseThrow();
        var field = screen.displayField().orElseThrow();
        var label = CodeBlock.of("$T.label(item.$N(), id)", Screens.class, field);
        var method = MethodSpec.methodBuilder("choices").addAnnotation(Override.class).addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(LIST, ClassName.get(FormOption.class)))
                .addParameter(TypeName.INT, "limit");
        access(operation).ifPresent(method::addAnnotation);
        return method
                .addStatement("var request = $T.newQuery().page(0).pageSize(limit)", operation.input().type().orElseThrow())
                .addStatement(
                        "return service.$N(request).getContent().stream().map(item -> {\n"
                                + "var id = idOf(item);\nreturn new $T(id, $L);\n}).toList()",
                        operation.service().method(), FormOption.class, label)
                .build();
    }

    // A child's list is shown on its parent's detail screen, which only exists when the parent has one
    private static boolean isChildSectionProvider(Screen screen) {
        return screen.parent().isPresent() && screen.parentDetail().isPresent() && screen.list().isPresent();
    }

    // ---- constants and constructor ----

    private List<FieldSpec> constants(Screen screen) {
        var constants = new ArrayList<FieldSpec>();
        constants.add(constant("SCREEN", ClassName.get(String.class), CodeBlock.of("$S", screen.type().canonicalName())));
        constants.add(constant("ROUTE", ClassName.get(String.class), CodeBlock.of("$S", screen.routeTemplate())));
        if (screen.list().isPresent()) {
            constants.add(constant(
                    "COLUMNS", ParameterizedTypeName.get(LIST, ClassName.get(ScreenColumn.class)),
                    CodeBlock.of(
                            "$T.of($L)", LIST, screen.columns().stream()
                                    .map(name -> CodeBlock.of(
                                            "$T.of($S, $L).withScreen(SCREEN)", ScreenColumn.class, name,
                                            screen.sortable().contains(name)))
                                    .collect(CodeBlock.joining(", ")))));
            constants.add(constant(
                    "SORTABLE", ParameterizedTypeName.get(SET, ClassName.get(String.class)),
                    CodeBlock.of(
                            "$T.of($L)", SET, screen.sortable().stream().sorted()
                                    .map(name -> CodeBlock.of("$S", name)).collect(CodeBlock.joining(", ")))));
            constants.add(constant(
                    "FILTERS", ParameterizedTypeName.get(LIST, ClassName.get(ScreenFilter.class)),
                    CodeBlock.of(
                            "$T.of($L)", LIST,
                            screen.filters().stream().map(this::filter).collect(CodeBlock.joining(", ")))));
        }
        constants.addAll(new FormHandlers(model).constants(screen));
        return constants;
    }

    static FieldSpec constant(String name, TypeName type, CodeBlock value) {
        return FieldSpec.builder(type, name, Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .initializer(value).build();
    }

    private CodeBlock filter(FilterSpec spec) {
        var declaration = CodeBlock.of(
                "$T.of($S, $T.$L, $T.$L).withScreen(SCREEN)", ScreenFilter.class,
                spec.name(), FILTER_OPERATOR, spec.operator().name(), FilterWidget.class, widgetOf(spec).name());
        return model.classification().isEnum(spec.type())
                ? CodeBlock.of("$L.withOptions($T.class)", declaration, spec.type())
                : declaration;
    }

    private FilterWidget widgetOf(FilterSpec spec) {
        var type = spec.type().toString();
        return switch (type) {
            case "java.lang.String" -> spec.operator() == Filter.Operator.FULL_TEXT
                    ? FilterWidget.SEARCH : FilterWidget.TEXT;
            case "java.lang.Boolean" -> FilterWidget.BOOLEAN;
            case "java.time.LocalDate" -> FilterWidget.DATE;
            case "java.time.LocalDateTime" -> FilterWidget.DATE_TIME;
            default -> model.classification().isEnum(spec.type()) ? FilterWidget.SELECT
                    : model.classification().typeOf(spec.type()) == FieldType.NUMBER
                    ? FilterWidget.NUMBER : FilterWidget.TEXT;
        };
    }

    private static MethodSpec constructor(Screen screen) {
        var constructor = MethodSpec.constructorBuilder().addModifiers(Modifier.PUBLIC)
                .addParameter(screen.service(), "service")
                .addParameter(ScreenViews.class, "views")
                .addParameter(
                        ParameterizedTypeName.get(
                                ClassName.get(ObjectProvider.class),
                                ClassName.get(ScreenAuthorization.class)), "authorizations")
                .addStatement("this.service = service")
                .addStatement("this.views = views")
                .addStatement(
                        "this.authorization = authorizations.getIfAvailable($T::allowAll)",
                        ScreenAuthorization.class);
        screen.detail().ifPresent(ignored -> constructor
                .addParameter(ChildSections.class, "children")
                .addStatement("this.children = children"));
        if (!screen.forms().isEmpty()) {
            constructor.addParameter(Forms.class, "forms").addStatement("this.forms = forms");
        }
        return constructor.build();
    }

    private static MethodSpec authorizationMethod() {
        return MethodSpec.methodBuilder("canAccess").addModifiers(Modifier.PRIVATE)
                .returns(TypeName.BOOLEAN).addParameter(String.class, "expression")
                .addStatement("return authorization.allows(expression)").build();
    }

    // ---- list ----

    private MethodSpec listHandler(Screen screen, Operation operation) {
        var method = handler("list", operation)
                .addAnnotation(GetMapping.class);
        pathVariables(screen).forEach(method::addParameter);
        method.addParameter(requestParam("page", "0", TypeName.INT, "page"))
                .addParameter(requestParam("size", String.valueOf(Screens.DEFAULT_PAGE_SIZE), TypeName.INT, "size"))
                .addParameter(optionalParam("sort", ClassName.get(String.class), "sort"));
        screen.filters().forEach(filter -> method.addParameter(
                optionalParam(filter.name(), filter.type(), filter.name() + "Filter")));
        var view = operation instanceof Operation.ViewQuery;
        if (view) {
            method.addParameter(Principal.class, "principal");
        }
        method.addParameter(Model.class, "model");
        var names = new ArrayList<CodeBlock>();
        screen.filters().forEach(filter -> {
            names.add(CodeBlock.of("$S", filter.name()));
            names.add(CodeBlock.of("$N", filter.name() + "Filter"));
        });
        pathExpansion(screen).ifPresent(code -> method.addStatement("var $N = $L", BASE, code));
        if (pathExpansion(screen).isEmpty()) {
            method.addStatement("var $N = ROUTE", BASE);
        }
        method.addStatement(
                "var state = $T.of(page, size, sort, $T.filterValues($L))", ScreenQuery.class,
                Screens.class, names.stream().collect(CodeBlock.joining(", ")));
        if (view) {
            method.addStatement("var result = service.$N($L)", operation.service().method(), arguments(screen, operation));
        } else {
            method.addCode(queryStatements(screen, operation));
            method.addStatement("var result = service.$N(request)", operation.service().method());
        }
        method.addStatement(
                "var screen = $T.of($S, $N, COLUMNS, FILTERS, state, result, item -> row(item, $N))",
                ListScreen.class, screen.plural(), BASE, BASE);
        parentLink(screen).ifPresent(link -> method.beginControlFlow("if (canAccess($S))", parentAccess(screen))
                .addStatement("screen = screen.withUp($L)", link).endControlFlow());
        screen.createForm().ifPresent(form -> method
                .beginControlFlow("if (canAccess($S))", form.operation().access().expression())
                .addStatement(
                        "screen = screen.withCreate(new $T($S, $N + $S))", ScreenLink.class,
                        "New " + screen.singular().toLowerCase(Locale.ROOT), BASE, form.segment())
                .endControlFlow());
        method.addStatement("model.addAttribute($S, screen)", "screen");
        method.addStatement("model.addAttribute($S, SCREEN)", "prefabScreenType")
                .addStatement("model.addAttribute($S, $S)", "prefabScreenKind", "list");
        return method.addStatement("return views.list(SCREEN)").build();
    }

    private CodeBlock queryStatements(Screen screen, Operation operation) {
        var queryType = operation.input().type().orElseThrow();
        var code = CodeBlock.builder()
                .addStatement("var request = $T.newQuery().page(state.page()).pageSize(state.size())", queryType);
        screen.parent().ifPresent(parent -> code.addStatement(
                "request.$N($N)", parent.idParameter(),
                parent.pathVariable()));
        code.addStatement("state.sort(SORTABLE).ifPresent(request::sort)");
        screen.filters().forEach(filter -> code.addStatement("request.$N($L)", filter.name(), filterValue(filter)));
        return code.build();
    }

    // A browser submits every field of a filter form; an empty text input means "not set"
    private static CodeBlock filterValue(FilterSpec filter) {
        var variable = filter.name() + "Filter";
        return filter.type().toString().equals("java.lang.String")
                ? CodeBlock.of("$T.blankToNull($N)", Screens.class, variable)
                : CodeBlock.of("$N", variable);
    }

    // ---- detail ----

    private MethodSpec detailHandler(Screen screen, Operation operation) {
        var method = handler("detail", operation)
                .addAnnotation(AnnotationSpec.builder(GetMapping.class).addMember("path", "$S", "/{id}").build());
        pathVariables(screen).forEach(method::addParameter);
        method.addParameter(pathVariable("id"));
        if (operation instanceof Operation.ViewQuery) {
            method.addParameter(Principal.class, "principal");
        }
        method.addParameter(Model.class, "model");
        guardParent(method, screen);
        method.addStatement(
                "var item = service.$N($L).orElseThrow(() -> new $T($S + id))",
                operation.service().method(), arguments(screen, operation), NotFoundException.class, screen.singular() + " ");
        pathExpansion(screen).ifPresentOrElse(
                code -> method.addStatement("var $N = $L", BASE, code),
                () -> method.addStatement("var $N = ROUTE", BASE));
        method.addStatement(
                "var screen = $T.of($S, id, fields(item, $N))", DetailScreen.class,
                screen.singular(), BASE);
        if (screen.list().isPresent()) {
            method.beginControlFlow("if (canAccess($S))", screen.list().orElseThrow().access().expression())
                    .addStatement("screen = screen.withList(new $T($S, $N))", ScreenLink.class, screen.plural(), BASE)
                    .endControlFlow();
        }
        parentLink(screen).ifPresent(link -> method.beginControlFlow("if (canAccess($S))", parentAccess(screen))
                .addStatement("screen = screen.withParent($L)", link).endControlFlow());
        method.addStatement("screen = screen.withChildren(children.sectionsOf(SCREEN, id))");
        var actions = new FormHandlers(model).actions(screen);
        if (!actions.isEmpty()) {
            method.addCode(actions).addStatement("screen = screen.withActions(actions)");
        }
        method.addStatement("model.addAttribute($S, screen)", "screen");
        method.addStatement("model.addAttribute($S, SCREEN)", "prefabScreenType")
                .addStatement("model.addAttribute($S, $S)", "prefabScreenKind", "detail");
        return method.addStatement("return views.detail(SCREEN)").build();
    }

    static void guardParent(MethodSpec.Builder method, Screen screen) {
        screen.parent().ifPresent(parent -> method
                .beginControlFlow("if (!service.$N($N, id))", ControllerUtil.BELONGS_TO_PARENT, parent.pathVariable())
                .addStatement("throw new $T($S + id)", NotFoundException.class, screen.singular() + " ")
                .endControlFlow());
    }

    // ---- downloads ----

    private MethodSpec downloadHandler(Screen screen, Operation.Download download) {
        var name = "download" + capitalize(download.field());
        var method = handler(name, download)
                .addAnnotation(AnnotationSpec.builder(GetMapping.class)
                        .addMember("path", "$S", "/{id}/" + download.field()).build())
                .returns(ParameterizedTypeName.get(
                        ClassName.get(ResponseEntity.class),
                        ClassName.get(InputStreamResource.class)));
        pathVariables(screen).forEach(method::addParameter);
        method.addParameter(pathVariable("id"));
        guardParent(method, screen);
        return method.addStatement(
                "return service.getById(id).map($T::$N).map($T::toResponseEntity)"
                        + ".orElseThrow(() -> new $T($S + id))",
                screen.type(), download.field(), BinaryControllerUtil.class, NotFoundException.class,
                capitalize(download.field()) + " of " + screen.singular() + " ").build();
    }

    // ---- rows and fields ----

    private MethodSpec rowMethod(Screen screen) {
        var cells = screen.columns().stream()
                .map(name -> field(
                        screen, screen.fields().stream()
                                .filter(candidate -> candidate.name().equals(name)).findFirst().orElseThrow()))
                .collect(CodeBlock.joining(",\n"));
        var access = screen.detail().map(operation -> operation.access().expression())
                .or(() -> screen.itemAccess()).orElse("denyAll()");
        var href = screen.idAccessor().isPresent() && (screen.detail().isPresent() || screen.itemRoute().isPresent())
                ? CodeBlock.of("canAccess($S) ? $T.child($N, id) : null", access, Screens.class, BASE)
                : CodeBlock.of("null");
        return MethodSpec.methodBuilder("row").addModifiers(Modifier.PRIVATE)
                .returns(ScreenRow.class)
                .addParameter(screen.type(), "item")
                .addParameter(String.class, BASE)
                .addStatement("var id = idOf(item)")
                .addStatement("return $T.of(id, $L, $T.of($L))", ScreenRow.class, href, LIST, cells)
                .build();
    }

    private MethodSpec fieldsMethod(Screen screen) {
        var all = screen.fields().stream().map(field -> field(screen, field)).collect(CodeBlock.joining(",\n"));
        return MethodSpec.methodBuilder("fields").addModifiers(Modifier.PRIVATE)
                .returns(ParameterizedTypeName.get(LIST, ClassName.get(ScreenField.class)))
                .addParameter(screen.type(), "item")
                .addParameter(String.class, BASE)
                .addStatement("var id = idOf(item)")
                .addStatement("return $T.of($L)", LIST, all.isEmpty() ? CodeBlock.of("") : all)
                .build();
    }

    private MethodSpec idMethod(Screen screen) {
        var method = MethodSpec.methodBuilder("idOf").addModifiers(Modifier.PRIVATE, Modifier.STATIC)
                .returns(String.class).addParameter(screen.type(), "item");
        screen.idAccessor().ifPresentOrElse(
                accessor -> method.addStatement("var reference = item.$N()", accessor)
                        .addStatement("return reference == null ? $S : reference.id()", ""),
                () -> method.addStatement("return $S", ""));
        return method.build();
    }

    // One ScreenField per response field; the kind comes from the field's Java type
    private CodeBlock field(Screen screen, OperationField field) {
        var access = CodeBlock.of("item.$N()", field.name());
        var type = model.classification().typeOf(field.type());
        var creation = isOwnId(screen, field)
                ? CodeBlock.of("$T.text($S, idOf(item))", ScreenField.class, field.name())
                : switch (type) {
            case TEXT -> CodeBlock.of("$T.text($S, $L)", ScreenField.class, field.name(), access);
            case NUMBER -> CodeBlock.of("$T.number($S, $L)", ScreenField.class, field.name(), access);
            case BOOLEAN -> CodeBlock.of("$T.bool($S, $L)", ScreenField.class, field.name(), access);
            case DATE_TIME -> CodeBlock.of("$T.dateTime($S, $L)", ScreenField.class, field.name(), access);
            case ENUM -> CodeBlock.of("$T.enumeration($S, $L)", ScreenField.class, field.name(), access);
            case REFERENCE -> {
                var target = model.classification().referenceTarget(field.type());
                var path = target.flatMap(model.targets()::detailPath);
                var targetAccess = target.flatMap(model.targets()::detailAccess);
                yield CodeBlock.of(
                        "$T.reference($S, $L, $L)", ScreenField.class, field.name(), access,
                        path.isPresent() && targetAccess.isPresent()
                                ? CodeBlock.of(
                                "canAccess($S) ? $S : null", targetAccess.orElseThrow(),
                                path.orElseThrow())
                                : CodeBlock.of("null"));
            }
            case BINARY -> {
                var download = screen.downloads().stream()
                        .filter(candidate -> candidate.field().equals(field.name())).findFirst();
                var href = download.flatMap(candidate -> screen.detail().map(detail -> FormHandlers.both(
                                candidate.access().expression(), detail.access().expression())))
                        .map(expression -> CodeBlock.of(
                                "canAccess($S) ? $T.child($T.child($N, id), $S) : null",
                                expression, Screens.class, Screens.class, BASE, field.name()))
                        .orElse(CodeBlock.of("null"));
                yield CodeBlock.of("$T.binary($S, $L, $L)", ScreenField.class, field.name(), access, href);
            }
            case OBJECT -> CodeBlock.of("$T.object($S, $L)", ScreenField.class, field.name(), access);
        };
        return CodeBlock.of(
                "$L.withJavaType($S).withScreen(SCREEN)", creation,
                model.classification().rawName(field.type()));
    }

    // The id of an aggregate is a reference to itself: show it as text instead of a link to the page that is open
    private boolean isOwnId(Screen screen, OperationField field) {
        return screen.idAccessor().filter(field.name()::equals).isPresent()
                && model.classification().referenceTarget(field.type()).filter(screen.type()::equals).isPresent();
    }

    // ---- child sections ----

    private static MethodSpec parentTypeMethod(String parentType) {
        return MethodSpec.methodBuilder("parentType").addAnnotation(Override.class).addModifiers(Modifier.PUBLIC)
                .returns(String.class).addStatement("return $S", parentType).build();
    }

    private MethodSpec sectionMethod(Screen screen) {
        var operation = screen.list().orElseThrow();
        var parent = screen.parent().orElseThrow();
        var method = MethodSpec.methodBuilder("section").addAnnotation(Override.class).addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(OPTIONAL, ClassName.get(ChildSection.class)))
                .addParameter(String.class, "parentId");
        access(operation).ifPresent(method::addAnnotation);
        return method
                .addStatement("var $N = $T.path(ROUTE, parentId)", BASE, Screens.class)
                .addStatement(
                        "var request = $T.newQuery().$N(parentId).pageSize($T.CHILD_PAGE_SIZE)",
                        operation.input().type().orElseThrow(), parent.idParameter(), Screens.class)
                .addStatement("var result = service.$N(request)", operation.service().method())
                .addStatement(
                        "return $T.of($T.of($S, $N, COLUMNS, result, item -> row(item, $N)))", OPTIONAL,
                        ChildSection.class, screen.plural(), BASE, BASE)
                .build();
    }

    // ---- shared parts ----

    static Optional<CodeBlock> parentLink(Screen screen) {
        return screen.parent().flatMap(parent -> screen.parentDetail().map(path -> CodeBlock.of(
                "new $T($S, $T.path($S, $N))", ScreenLink.class,
                Screens.humanize(parent.type().simpleName()), Screens.class, path + "/{}", parent.pathVariable())));
    }

    private String parentAccess(Screen screen) {
        return screen.parent().flatMap(parent -> model.targets().detailAccess(parent.type())).orElse("denyAll()");
    }

    static Optional<CodeBlock> pathExpansion(Screen screen) {
        var variables = screen.routeVariables();
        return variables.isEmpty() ? Optional.empty() : Optional.of(CodeBlock.of(
                "$T.path(ROUTE, $L)", Screens.class,
                variables.stream().map(name -> CodeBlock.of("$N", name)).collect(CodeBlock.joining(", "))));
    }

    static List<ParameterSpec> pathVariables(Screen screen) {
        return screen.routeVariables().stream().map(ScreenControllerWriter::pathVariable).toList();
    }

    static ParameterSpec pathVariable(String name) {
        return ParameterSpec.builder(String.class, name)
                .addAnnotation(AnnotationSpec.builder(PathVariable.class).addMember("name", "$S", name).build())
                .build();
    }

    private static ParameterSpec requestParam(String name, String defaultValue, TypeName type, String variable) {
        return ParameterSpec.builder(type, variable)
                .addAnnotation(AnnotationSpec.builder(RequestParam.class).addMember("name", "$S", name)
                        .addMember("defaultValue", "$S", defaultValue).build())
                .build();
    }

    private static ParameterSpec optionalParam(String name, TypeName type, String variable) {
        return ParameterSpec.builder(type, variable)
                .addAnnotation(AnnotationSpec.builder(RequestParam.class).addMember("name", "$S", name)
                        .addMember("required", "$L", false).build())
                .build();
    }

    static MethodSpec.Builder handler(String name, Operation operation) {
        return handler(name, operation.access().expression());
    }

    static MethodSpec.Builder handler(String name, String accessExpression) {
        var method = MethodSpec.methodBuilder(name).addModifiers(Modifier.PUBLIC).returns(String.class);
        access(accessExpression).ifPresent(method::addAnnotation);
        return method;
    }

    static Optional<AnnotationSpec> access(Operation operation) {
        return access(operation.access().expression());
    }

    static Optional<AnnotationSpec> access(String expression) {
        return ControllerUtil.SECURITY_INCLUDED
                ? Optional.of(AnnotationSpec.builder(PRE_AUTHORIZE).addMember("value", "$S", expression).build())
                : Optional.empty();
    }

    // The arguments of the service call, in the order of the generated service method
    static CodeBlock arguments(Screen screen, Operation operation) {
        return operation.service().parameters().stream().map(parameter -> switch (parameter.role()) {
            case ID -> CodeBlock.of("id");
            case PRINCIPAL -> CodeBlock.of("principal");
            case PAGE -> CodeBlock.of("$T.of(state.page(), state.size())", PageRequest.class);
            case FILTER -> CodeBlock.of("$N", parameter.name() + "Filter");
            case PARENT_ID -> CodeBlock.of("$N", screen.parent().orElseThrow().pathVariable());
            case REQUEST -> CodeBlock.of("request");
            case KEY, QUERY -> throw new IllegalStateException(
                    "Unsupported service parameter %s of %s".formatted(parameter.role(), operation.name()));
        }).collect(CodeBlock.joining(", "));
    }

    static String capitalize(String value) {
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
