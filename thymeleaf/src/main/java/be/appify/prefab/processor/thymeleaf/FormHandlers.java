package be.appify.prefab.processor.thymeleaf;

import be.appify.prefab.core.annotations.validation.ContentType;
import be.appify.prefab.core.annotations.validation.FileSize;
import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.thymeleaf.ConfirmScreen;
import be.appify.prefab.thymeleaf.FieldType;
import be.appify.prefab.thymeleaf.FormDefinition;
import be.appify.prefab.thymeleaf.FormExchange;
import be.appify.prefab.thymeleaf.FormOutcome;
import be.appify.prefab.thymeleaf.FormValues;
import be.appify.prefab.thymeleaf.ScreenAction;
import be.appify.prefab.thymeleaf.ScreenLink;
import be.appify.prefab.thymeleaf.Screens;
import com.palantir.javapoet.AnnotationSpec;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import com.palantir.javapoet.FieldSpec;
import com.palantir.javapoet.MethodSpec;
import com.palantir.javapoet.ParameterizedTypeName;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.NotNull;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static be.appify.prefab.processor.thymeleaf.ScreenControllerWriter.BASE;

/**
 * Writes the handlers of the operations that change something: the form of a create or update, the button of an
 * update without input and the confirmation of a delete. They bind the request into the operation's request record
 * with the shared {@code FormPage}, call the generated service and redirect with a message (post/redirect/get).
 */
final class FormHandlers {
    private static final ClassName SET = ClassName.get(Set.class);
    private static final ClassName STRING = ClassName.get(String.class);
    private static final String ITEM = "item";
    private static final String PERMIT_ALL = "permitAll()";

    private final ScreenModel model;

    FormHandlers(ScreenModel model) {
        this.model = model;
    }

    // ---- constants ----

    List<FieldSpec> constants(Screen screen) {
        var constants = new ArrayList<FieldSpec>();
        screen.forms().stream().filter(form -> form.request().isPresent())
                .forEach(form -> constants.add(ScreenControllerWriter.constant(
                        form.constant(),
                        ClassName.get(FormDefinition.class), definition(screen, form))));
        if (hasPrefill(screen)) {
            constants.add(ScreenControllerWriter.constant(
                    "READABLE", ParameterizedTypeName.get(SET, STRING),
                    CodeBlock.of(
                            "$T.of($L)", SET, screen.fields().stream()
                                    .map(field -> CodeBlock.of("$S", field.name())).collect(CodeBlock.joining(", ")))));
        }
        return constants;
    }

    private CodeBlock definition(Screen screen, ScreenForm form) {
        var title = form.kind() == ScreenForm.Kind.CREATE ? "New " + subject(screen)
                : screen.subject() + ": " + form.label().toLowerCase(Locale.ROOT);
        var submit = form.kind() == ScreenForm.Kind.CREATE ? "Create" : form.label();
        var code = CodeBlock.builder().add(
                "$T.of($T.class, $S, $S)", FormDefinition.class,
                form.request().orElseThrow(), title, submit);
        uploadRules(form).forEach(code::add);
        for (var field : form.operation().input().fields()) {
            field.doc().ifPresent(doc -> code.add("\n.withHelp($S, $S)", field.name(), doc));
            field.example().ifPresent(example -> code.add("\n.withExample($S, $S)", field.name(), example));
            model.classification().referenceTarget(field.type()).filter(ignoredTarget ->
                            model.classification().typeOf(field.type()) == FieldType.REFERENCE)
                    .ifPresent(target -> code.add("\n.withReference($S, $S)", field.name(), target.canonicalName()));
        }
        return code.build();
    }

    // The request record carries no constraint of a file; they sit on the parameter of the operation
    private List<CodeBlock> uploadRules(ScreenForm form) {
        if (!(form.operation().source() instanceof ExecutableElement executable)) {
            return List.of();
        }
        return executable.getParameters().stream()
                .filter(parameter -> form.operation().input().fields().stream().anyMatch(field ->
                        field.name().equals(parameter.getSimpleName().toString())
                                && model.classification().typeOf(field.type()) == FieldType.BINARY))
                .map(parameter -> {
                    var size = Optional.ofNullable(parameter.getAnnotation(FileSize.class)).map(FileSize::max);
                    var types = Optional.ofNullable(parameter.getAnnotation(ContentType.class))
                            .map(ContentType::value).orElse(new String[0]);
                    var arguments = CodeBlock.builder().add(
                            "$S, $L, $LL", parameter.getSimpleName().toString(),
                            parameter.getAnnotation(NotNull.class) != null,
                            size.filter(max -> max != Integer.MAX_VALUE).map(Object::toString).orElse("-1"));
                    Stream.of(types).forEach(type -> arguments.add(", $S", type));
                    return CodeBlock.of("\n.withUpload($L)", arguments.build());
                }).toList();
    }

    private boolean hasPrefill(Screen screen) {
        return screen.forms().stream().anyMatch(form -> prefills(screen, form));
    }

    // A form is prefilled from the item when the screens can show the item and the form has a field to fill
    private boolean prefills(Screen screen, ScreenForm form) {
        return screen.detail().isPresent() && form.kind() == ScreenForm.Kind.EDIT && form.request().isPresent()
                && form.operation().input().fields().stream().anyMatch(field ->
                model.classification().typeOf(field.type()) != FieldType.BINARY
                        && screen.fields().stream().anyMatch(shown -> shown.name().equals(field.name())));
    }

    // ---- detail actions ----

    CodeBlock actions(Screen screen) {
        var forms = screen.forms().stream().filter(ScreenForm::onItem).toList();
        if (forms.isEmpty()) {
            return CodeBlock.of("");
        }
        var code = CodeBlock.builder().addStatement("var actions = new $T<$T>()", ArrayList.class, ScreenAction.class);
        forms.forEach(form -> {
            var path = CodeBlock.of(
                    "$T.child($T.child($N, id), $S)", Screens.class, Screens.class, BASE,
                    form.command());
            var action = switch (form.kind()) {
                case ACTION -> CodeBlock.of("$T.button($S, $L)", ScreenAction.class, form.label(), path);
                case DELETE -> CodeBlock.of("$T.link($S, $L)", ScreenAction.class, "Delete", path);
                default -> CodeBlock.of("$T.link($S, $L)", ScreenAction.class, form.label(), path);
            };
            code.beginControlFlow("if (canAccess($S))", actionAccess(screen, form))
                    .addStatement("actions.add($L)", action)
                    .endControlFlow();
        });
        return code.build();
    }

    private static String actionAccess(Screen screen, ScreenForm form) {
        return form.kind() == ScreenForm.Kind.EDIT && screen.detail().isPresent() && form.request().isPresent()
                ? accessWithRead(screen, form) : form.operation().access().expression();
    }

    // ---- handlers ----

    List<MethodSpec> methods(Screen screen, ScreenForm form) {
        return switch (form.kind()) {
            case CREATE -> List.of(showCreate(screen, form), submitCreate(screen, form));
            case EDIT -> List.of(showEdit(screen, form), submitEdit(screen, form));
            case ACTION -> List.of(runAction(screen, form));
            case DELETE -> List.of(confirmDelete(screen, form), runDelete(screen, form));
        };
    }

    private MethodSpec showCreate(Screen screen, ScreenForm form) {
        var method = handler("show", form).addAnnotation(get(form));
        ScreenControllerWriter.pathVariables(screen).forEach(method::addParameter);
        method.addParameter(Model.class, "model");
        base(method, screen);
        method.addStatement("var page = forms.page(SCREEN, $N, $N + $S)", form.constant(), BASE, form.segment());
        cancel(screen, form).ifPresent(link -> method
                .beginControlFlow("if (canAccess($S))", link.access())
                .addStatement("page.up($L)", link.link())
                .endControlFlow());
        return method.addStatement("return page.open(model)").build();
    }

    private MethodSpec submitCreate(Screen screen, ScreenForm form) {
        var method = handler("submit", form).addAnnotation(post(form));
        ScreenControllerWriter.pathVariables(screen).forEach(method::addParameter);
        exchangeParameters(method);
        base(method, screen);
        method.addStatement("var page = forms.page(SCREEN, $N, $N + $S)", form.constant(), BASE, form.segment());
        cancel(screen, form).ifPresent(link -> method
                .beginControlFlow("if (canAccess($S))", link.access())
                .addStatement("page.up($L)", link.link())
                .endControlFlow());
        return method.addCode(submission(
                CodeBlock.of("page"), form, createCall(screen, form),
                createTarget(screen, form), createMessage(screen, form))).build();
    }

    // The operation runs inside the form page, which shows the form again when it is rejected
    private static CodeBlock submission(
            CodeBlock page,
            ScreenForm form,
            CodeBlock call,
            CodeBlock target,
            String message
    ) {
        return CodeBlock.builder()
                .add(
                        "return $L.submit(new $T(http, response, model, redirect), ($T request) -> {\n", page,
                        FormExchange.class, form.request().orElseThrow())
                .indent()
                .add(call)
                .addStatement("return $T.redirect($L, $S)", FormOutcome.class, target, message)
                .unindent()
                .add("});\n")
                .build();
    }

    private CodeBlock createCall(Screen screen, ScreenForm form) {
        var arguments = ScreenControllerWriter.arguments(screen, form.operation());
        return returnsId(form)
                ? CodeBlock.builder().addStatement(
                "var created = service.$N($L)", form.operation().service().method(),
                arguments).build()
                : CodeBlock.builder().addStatement(
                "service.$N($L)", form.operation().service().method(),
                arguments).build();
    }

    // Only a create of the aggregate itself, or of the create form of a view, answers the id of what it created
    private static boolean returnsId(ScreenForm form) {
        return form.operation() instanceof Operation.Create
                || form.operation() instanceof Operation.ViewCommand command
                && command.source() instanceof TypeElement;
    }

    private CodeBlock createTarget(Screen screen, ScreenForm form) {
        if (returnsId(form)) {
            if (screen.detail().isPresent()) {
                return CodeBlock.of("$T.child($N, created)", Screens.class, BASE);
            }
            if (screen.itemRoute().isPresent()) {
                return CodeBlock.of("$T.child($S, created)", Screens.class, screen.itemRoute().get());
            }
        }
        return collection(screen);
    }

    private static String createMessage(Screen screen, ScreenForm form) {
        return form.operation() instanceof Operation.AsyncCreate
                ? "Your request to create a %s was accepted.".formatted(subject(screen))
                : "%s created.".formatted(screen.subject());
    }

    private MethodSpec showEdit(Screen screen, ScreenForm form) {
        var method = ScreenControllerWriter.handler(
                        "show" + capitalize(form.name()),
                        prefills(screen, form) ? accessWithRead(screen, form) : form.operation().access().expression())
                .addAnnotation(get(form));
        ScreenControllerWriter.pathVariables(screen).forEach(method::addParameter);
        method.addParameter(ScreenControllerWriter.pathVariable("id")).addParameter(Model.class, "model");
        ScreenControllerWriter.guardParent(method, screen);
        base(method, screen);
        method.addStatement(
                "var page = forms.page(SCREEN, $N, $T.child($T.child($N, id), $S))", form.constant(),
                Screens.class, Screens.class, BASE, form.command());
        cancel(screen, form).ifPresent(link -> method
                .beginControlFlow("if (canAccess($S))", link.access())
                .addStatement("page.up($L)", link.link())
                .endControlFlow());
        if (prefills(screen, form)) {
            method.addStatement(
                    "var $N = service.getById(id).orElseThrow(() -> new $T($S + id))", ITEM,
                    NotFoundException.class, screen.subject() + " ");
            method.addStatement(
                    "page.prefilled($T.prefill($N, $T.class, READABLE))", FormValues.class, ITEM,
                    form.request().orElseThrow());
        }
        return method.addStatement("return page.open(model)").build();
    }

    private MethodSpec submitEdit(Screen screen, ScreenForm form) {
        var method = handler("submit", form).addAnnotation(post(form));
        ScreenControllerWriter.pathVariables(screen).forEach(method::addParameter);
        method.addParameter(ScreenControllerWriter.pathVariable("id"));
        exchangeParameters(method);
        ScreenControllerWriter.guardParent(method, screen);
        base(method, screen);
        method.addStatement(
                "var page = forms.page(SCREEN, $N, $T.child($T.child($N, id), $S))", form.constant(),
                Screens.class, Screens.class, BASE, form.command());
        cancel(screen, form).ifPresent(link -> method
                .beginControlFlow("if (canAccess($S))", link.access())
                .addStatement("page.up($L)", link.link())
                .endControlFlow());
        return method.addCode(submission(
                CodeBlock.of("page"), form, itemCall(screen, form), itemTarget(screen),
                updateMessage(screen))).build();
    }

    private MethodSpec runAction(Screen screen, ScreenForm form) {
        var method = handler("run", form).addAnnotation(post(form));
        ScreenControllerWriter.pathVariables(screen).forEach(method::addParameter);
        method.addParameter(ScreenControllerWriter.pathVariable("id")).addParameter(RedirectAttributes.class, "redirect");
        ScreenControllerWriter.guardParent(method, screen);
        base(method, screen);
        method.addCode(itemCall(screen, form));
        return method.addStatement(
                "return $T.redirect(redirect, $L, $S)", Screens.class, itemTarget(screen),
                updateMessage(screen)).build();
    }

    // An update answers with the aggregate or empty when it does not exist; a view command answers whatever it likes
    private CodeBlock itemCall(Screen screen, ScreenForm form) {
        var call = CodeBlock.of(
                "service.$N($L)", form.operation().service().method(),
                ScreenControllerWriter.arguments(screen, form.operation()));
        var absent = form.operation() instanceof Operation.Update || form.operation() instanceof Operation.AsyncUpdate;
        return absent
                ? CodeBlock.builder().addStatement(
                "$L.orElseThrow(() -> new $T($S + id))", call,
                NotFoundException.class, screen.subject() + " ").build()
                : CodeBlock.builder().addStatement("$L", call).build();
    }

    private MethodSpec confirmDelete(Screen screen, ScreenForm form) {
        var method = handler("confirm", form).addAnnotation(get(form));
        ScreenControllerWriter.pathVariables(screen).forEach(method::addParameter);
        method.addParameter(ScreenControllerWriter.pathVariable("id")).addParameter(Model.class, "model");
        ScreenControllerWriter.guardParent(method, screen);
        base(method, screen);
        var singular = subject(screen);
        method.addStatement("var cancel = $T.<$T>empty()", Optional.class, ScreenLink.class)
                .beginControlFlow("if (canAccess($S))", itemAccess(screen))
                .addStatement(
                        "cancel = $T.of(new $T($S, $L))", Optional.class, ScreenLink.class,
                        "Cancel", itemTarget(screen))
                .endControlFlow();
        return method.addStatement(
                        "model.addAttribute($S, new $T($S, $S, $T.child($T.child($N, id), $S), $S, cancel))",
                        "screen", ConfirmScreen.class, "Delete " + singular,
                        "This permanently deletes the %s. Are you sure?".formatted(singular),
                        Screens.class, Screens.class, BASE, form.command(), "Delete")
                .addStatement("model.addAttribute($S, SCREEN)", "prefabScreenType")
                .addStatement("model.addAttribute($S, $S)", "prefabScreenKind", "confirm")
                .addStatement("return views.confirm(SCREEN)").build();
    }

    private MethodSpec runDelete(Screen screen, ScreenForm form) {
        var method = handler("run", form).addAnnotation(post(form));
        ScreenControllerWriter.pathVariables(screen).forEach(method::addParameter);
        method.addParameter(ScreenControllerWriter.pathVariable("id")).addParameter(RedirectAttributes.class, "redirect");
        ScreenControllerWriter.guardParent(method, screen);
        base(method, screen);
        method.addStatement(
                "service.$N($L)", form.operation().service().method(),
                ScreenControllerWriter.arguments(screen, form.operation()));
        return method.addStatement(
                "return $T.redirect(redirect, $L, $S)", Screens.class, collection(screen),
                "%s deleted.".formatted(screen.subject())).build();
    }

    // ---- shared parts ----

    private static MethodSpec.Builder handler(String prefix, ScreenForm form) {
        return ScreenControllerWriter.handler(prefix + capitalize(form.name()), form.operation());
    }

    // Prefilling an update form reads the item, so the user needs the read access of the item as well
    private static String accessWithRead(Screen screen, ScreenForm form) {
        return both(
                form.operation().access().expression(),
                screen.detail().map(operation -> operation.access().expression()).orElse(PERMIT_ALL));
    }

    /**
     * The expression that holds when both hold; {@code permitAll()} adds nothing.
     */
    static String both(String first, String second) {
        if (second.equals(PERMIT_ALL) || second.equals(first)) {
            return first;
        }
        return first.equals(PERMIT_ALL) ? second : "(%s) and (%s)".formatted(first, second);
    }

    private static AnnotationSpec get(ScreenForm form) {
        return AnnotationSpec.builder(GetMapping.class).addMember("path", "$S", form.segment()).build();
    }

    private static AnnotationSpec post(ScreenForm form) {
        return AnnotationSpec.builder(PostMapping.class).addMember("path", "$S", form.segment()).build();
    }

    private static void exchangeParameters(MethodSpec.Builder method) {
        method.addParameter(HttpServletRequest.class, "http")
                .addParameter(HttpServletResponse.class, "response")
                .addParameter(Model.class, "model")
                .addParameter(RedirectAttributes.class, "redirect");
    }

    private static void base(MethodSpec.Builder method, Screen screen) {
        ScreenControllerWriter.pathExpansion(screen).ifPresentOrElse(
                code -> method.addStatement("var $N = $L", BASE, code),
                () -> method.addStatement("var $N = ROUTE", BASE));
    }

    // Where the user lands after leaving a form without saving it
    private Optional<CancelLink> cancel(Screen screen, ScreenForm form) {
        Optional<CodeBlock> target = form.onItem() ? Optional.of(itemTarget(screen)) : collectionOrEmpty(screen);
        var access = form.onItem() ? itemAccess(screen) : collectionAccess(screen);
        return target.map(path -> new CancelLink(
                CodeBlock.of("new $T($S, $L)", ScreenLink.class, "Cancel", path),
                access));
    }

    private Optional<CodeBlock> collectionOrEmpty(Screen screen) {
        return screen.list().isPresent() || screen.parentDetail().isPresent() || screen.itemRoute().isPresent()
                ? Optional.of(collection(screen)) : Optional.empty();
    }

    // The screen of the item that was changed, or the closest screen there is
    private CodeBlock itemTarget(Screen screen) {
        if (screen.detail().isPresent()) {
            return CodeBlock.of("$T.child($N, id)", Screens.class, BASE);
        }
        if (screen.itemRoute().isPresent()) {
            return CodeBlock.of("$T.child($S, id)", Screens.class, screen.itemRoute().get());
        }
        return collection(screen);
    }

    // The screen that lists the items, or the closest screen there is
    private CodeBlock collection(Screen screen) {
        if (screen.list().isPresent()) {
            return CodeBlock.of("$N", BASE);
        }
        var parent = ScreenControllerWriter.parentLink(screen);
        if (parent.isPresent()) {
            return CodeBlock.of("$L.href()", parent.get());
        }
        return CodeBlock.of("$S", screen.itemRoute().orElse(ScreenTargets.ROOT));
    }

    private String itemAccess(Screen screen) {
        return screen.detail().map(operation -> operation.access().expression())
                .or(() -> screen.itemAccess())
                .or(() -> screen.list().map(operation -> operation.access().expression()))
                .orElseGet(() -> parentAccess(screen));
    }

    private String collectionAccess(Screen screen) {
        return screen.list().map(operation -> operation.access().expression())
                .or(() -> screen.itemAccess())
                .orElseGet(() -> parentAccess(screen));
    }

    private String parentAccess(Screen screen) {
        return screen.parent().flatMap(parent -> model.targets().detailAccess(parent.type())).orElse(PERMIT_ALL);
    }

    private record CancelLink(CodeBlock link, String access) {
    }

    private static String updateMessage(Screen screen) {
        return "%s updated.".formatted(screen.subject());
    }

    private static String subject(Screen screen) {
        return screen.subject().toLowerCase(Locale.ROOT);
    }

    private static String capitalize(String value) {
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
