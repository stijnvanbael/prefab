package be.appify.prefab.processor.thymeleaf;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.frontend.ExposedOperations;
import be.appify.prefab.processor.frontend.FrontendPlugin;
import be.appify.prefab.processor.frontend.FrontendPolicy;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.ViewOperations;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The Thymeleaf frontend (decision-017). For every aggregate and {@code @ViewOf} view that exposes a get-by-id or a list
 * operation to {@link Frontend#THYMELEAF} it generates a thin screen controller that calls the generated service and
 * fills the frontend-owned screen model. The pages are not generated: the shared templates in the {@code prefab-thymeleaf}
 * jar render every aggregate from the fields they are given, so a new field appears on its screens without any change
 * to templates.
 *
 * <p>The default policy is {@link FrontendPolicy#ALL_PUBLIC}: every public operation is exposed unless frontends are
 * selected explicitly.
 */
public class ThymeleafFrontendPlugin implements FrontendPlugin {
    private PrefabContext context;
    private ScreenModel model;

    /**
     * Creates a new instance of ThymeleafFrontendPlugin.
     */
    public ThymeleafFrontendPlugin() {
    }

    @Override
    public void initContext(PrefabContext context) {
        this.context = context;
        this.model = new ScreenModel(context, this);
    }

    @Override
    public String id() {
        return Frontend.THYMELEAF;
    }

    @Override
    public FrontendPolicy defaultPolicy() {
        return FrontendPolicy.ALL_PUBLIC;
    }

    @Override
    public void writeFrontend(AggregateOperations aggregate, List<Operation> exposed) {
        model.of(aggregate, exposed).ifPresent(screen ->
                new ScreenControllerWriter(context.processingEnvironment(), model).write(screen));
    }

    @Override
    public void writeFrontend(ViewOperations view, List<Operation> exposed) {
        model.of(view, exposed).ifPresent(screen ->
                new ScreenControllerWriter(context.processingEnvironment(), model).write(screen));
    }

    @Override
    public Optional<String> agentContextSection(List<ExposedOperations> aggregates) {
        var out = new StringBuilder("## Screens\n\n");
        aggregates.stream()
                .sorted(Comparator.comparing(exposed -> exposed.aggregate().aggregate().canonicalName()))
                .forEach(exposed -> model.of(exposed.aggregate(), exposed.operations()).ifPresent(screen -> {
                    out.append("### %s\n\n".formatted(screen.type().simpleName()));
                    screen.list().ifPresent(ignored -> out.append("- `GET %s` (list)\n".formatted(screen.route())));
                    screen.detail().ifPresent(ignored -> out.append("- `GET %s/{id}` (detail)\n".formatted(screen.route())));
                    screen.downloads().forEach(download -> out.append("- `GET %s/{id}/%s` (download)\n"
                            .formatted(screen.route(), download.field())));
                    screen.forms().forEach(form -> out.append("- %s\n".formatted(describe(screen, form))));
                    out.append('\n');
                }));
        if (out.length() == "## Screens\n\n".length()) {
            return Optional.empty();
        }
        out.append("""
                ### Navigation and shell

                - `GET /ui` is the landing page. Every top-level aggregate and view with a list is in the navigation; \
                breadcrumbs follow the `@Parent` path of the URL.
                - Generated screen handlers enforce each operation's `@Security`; links and actions are omitted when \
                the current user lacks access. List, detail, reference-choice and child-section data come from the \
                generated service, which remains responsible for tenant and owner scoping.
                - With `prefab-security`, browser screens use session-based form login and CSRF-protected forms; the \
                stateless bearer-token API chain is unchanged.
                - Group, order, rename or hide a link with `prefab.thymeleaf.navigation.items.<plural>.{group,order,label,hidden}` \
                and `prefab.thymeleaf.navigation.groups`.
                - Add an own page: a `@Controller` whose template starts with \
                `th:replace="~{prefab/fragments/layout :: page(~{::title}, ~{::main})}"` (with `<main id="main">`), plus a \
                `NavigationContributor` bean returning `NavigationEntry.of(key, label, path)`.
                """);
        out.append("""

                ### Customize generated screen templates

                - Replace one page under `templates/prefab/screens/<fully.qualified.Type>/<kind>.html`, or a named \
                slot under `templates/prefab/fragments/screens/<type>/<kind>/<slot>.html`.
                - Replace a display widget under `templates/prefab/widgets/fields/<type>/<field-path>.html` or \
                `widgets/types/<fully.qualified.JavaType>.html`; form inputs use the equivalent `prefab/inputs/` paths.
                - Resolution is application > selected theme > Prefab defaults; field-specific widgets win within each \
                layer. Startup reports stale page, fragment and field/type paths.
                - Eject a default page with `java -cp <path-to-prefab-thymeleaf.jar> \
                be.appify.prefab.thymeleaf.TemplateEjector <fully.qualified.Type> <list|detail|form|confirm> src/main/resources`.
                """);
        return Optional.of(out.toString());
    }

    private static String describe(Screen screen, ScreenForm form) {
        var path = screen.route() + form.segment();
        return switch (form.kind()) {
            case CREATE -> "`GET`, `POST %s` (create form)".formatted(path);
            case EDIT -> "`GET`, `POST %s` (update form)".formatted(path);
            case ACTION -> "`POST %s` (action)".formatted(path);
            case DELETE -> "`GET`, `POST %s` (delete confirmation)".formatted(path);
        };
    }
}
