package be.appify.prefab.processor.frontend;

import be.appify.prefab.core.annotations.Frontend;
import be.appify.prefab.core.api.PrefabApi;
import be.appify.prefab.processor.PrefabContext;
import be.appify.prefab.processor.PrefabPlugin;
import be.appify.prefab.processor.error.NameSuggestions;
import be.appify.prefab.processor.operation.AggregateOperations;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.ViewOperations;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * The frontends on the annotation processor path, with the default policy each one applies in this compilation.
 *
 * <p>A frontend's policy is {@link FrontendPlugin#defaultPolicy()}, unless the application overrides it with
 * {@code -Aprefab.frontend.<id>.default=all|explicit}.
 */
@PrefabApi
public final class Frontends {
    /** Prefix of the compiler option that overrides the default policy of a frontend. */
    public static final String OPTION_PREFIX = "prefab.frontend.";
    /** Suffix of the compiler option that overrides the default policy of a frontend. */
    public static final String OPTION_SUFFIX = ".default";

    private static final Map<String, String> MODULES = Map.of(
            Frontend.REST, "prefab-rest",
            Frontend.MCP, "prefab-mcp",
            Frontend.GRAPHQL, "prefab-graphql",
            Frontend.THYMELEAF, "prefab-thymeleaf");

    private final Map<String, FrontendPlugin> plugins;
    private final Map<String, String> options;

    private Frontends(Map<String, FrontendPlugin> plugins, Map<String, String> options) {
        this.plugins = plugins;
        this.options = options;
    }

    /**
     * Collects the frontends among the plugins of a compilation.
     *
     * @param plugins the plugins in execution order
     * @param options the annotation processor options
     * @return the frontends; when two plugins declare the same id the first one in execution order wins
     */
    public static Frontends of(List<PrefabPlugin> plugins, Map<String, String> options) {
        var byId = new LinkedHashMap<String, FrontendPlugin>();
        plugins.stream()
                .filter(FrontendPlugin.class::isInstance)
                .map(FrontendPlugin.class::cast)
                .forEach(plugin -> byId.putIfAbsent(plugin.id(), plugin));
        return new Frontends(byId, Map.copyOf(options));
    }

    /**
     * Collects the frontends of a compilation.
     *
     * @param context the processing context
     * @return the frontends
     */
    public static Frontends of(PrefabContext context) {
        return of(context.plugins(), context.processingEnvironment().getOptions());
    }

    /**
     * Returns the name of the compiler option that overrides the default policy of a frontend.
     *
     * @param id the frontend id
     * @return {@code prefab.frontend.<id>.default}
     */
    public static String optionName(String id) {
        return OPTION_PREFIX + id + OPTION_SUFFIX;
    }

    /** Returns the ids of the frontends on the processor path, in alphabetical order. */
    public Set<String> ids() {
        return new TreeSet<>(plugins.keySet());
    }

    /**
     * Returns the frontends on the processor path.
     *
     * @return the frontends ordered by id
     */
    public List<FrontendPlugin> plugins() {
        return plugins.values().stream().sorted(Comparator.comparing(FrontendPlugin::id)).toList();
    }

    /**
     * Returns the selection rule of a frontend, with the policy that applies in this compilation.
     *
     * @param plugin the frontend
     * @return the selection; an invalid option value falls back to the frontend's own default (it is reported by
     *         {@link #problems()})
     */
    public FrontendSelection selectionOf(FrontendPlugin plugin) {
        return selection(plugin.id());
    }

    /**
     * Returns the selection rule for a frontend id. A frontend that is not on the processor path does not expose
     * operations unless they explicitly select that frontend.
     *
     * @param id the frontend id
     * @return the selection; an absent frontend exposes only explicitly selected operations
     */
    public FrontendSelection selection(String id) {
        var fallback = Optional.ofNullable(plugins.get(id)).map(FrontendPlugin::defaultPolicy)
                .orElse(FrontendPolicy.EXPLICIT);
        var override = Optional.ofNullable(options.get(optionName(id))).flatMap(FrontendPolicy::parse);
        return new FrontendSelection(id, override.orElse(fallback));
    }

    /**
     * Returns the operations of an aggregate that a frontend exposes.
     *
     * @param plugin    the frontend
     * @param aggregate the aggregate
     * @return the operations in model order; empty when the frontend exposes none
     */
    public List<Operation> exposedBy(FrontendPlugin plugin, AggregateOperations aggregate) {
        var selection = selectionOf(plugin);
        return aggregate.operations(operation -> selection.exposes(operation, aggregate.frontends()));
    }

    /**
     * Returns the operations of a view that a frontend exposes.
     *
     * @param plugin the frontend
     * @param view   the view or command type
     * @return the operations in model order; empty when the frontend exposes none
     */
    public List<Operation> exposedBy(FrontendPlugin plugin, ViewOperations view) {
        var selection = selectionOf(plugin);
        return view.operations().stream().filter(operation -> selection.exposes(operation, view.frontends())).toList();
    }

    /**
     * Returns the aggregates that have at least one operation a frontend exposes.
     *
     * @param plugin     the frontend
     * @param aggregates the aggregates
     * @return the aggregates with their exposed operations, in the order given
     */
    public List<ExposedOperations> exposedBy(FrontendPlugin plugin, List<AggregateOperations> aggregates) {
        return aggregates.stream()
                .map(aggregate -> new ExposedOperations(aggregate, exposedBy(plugin, aggregate)))
                .filter(exposed -> !exposed.operations().isEmpty())
                .toList();
    }

    /**
     * Describes why an id is not usable.
     *
     * @param id the id that no frontend declares
     * @return a message that names the module to add when the id belongs to a known frontend
     */
    public String unknownIdMessage(String id) {
        var available = ids().isEmpty() ? "(none)" : String.join(", ", ids());
        var module = MODULES.get(id);
        var fix = module == null
                ? "check the spelling of the id, or add the module that provides this frontend to the annotation"
                        + " processor path"
                : "add the " + module + " module to the annotation processor path";
        var closest = NameSuggestions.closest(id, ids()).map(name -> " Did you mean '%s'?".formatted(name)).orElse("");
        return "unknown frontend '%s'. Available frontends: %s.%s\nSuggested fix: %s"
                .formatted(id, available, closest, fix);
    }

    /**
     * Finds problems in the {@code prefab.frontend.<id>.default} options.
     *
     * @return one message per option that names an unknown frontend or has a value other than {@code all} or
     *         {@code explicit}
     */
    public List<String> problems() {
        var problems = new ArrayList<String>();
        options.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(OPTION_PREFIX) && entry.getKey().endsWith(OPTION_SUFFIX))
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    var id = entry.getKey().substring(OPTION_PREFIX.length(),
                            entry.getKey().length() - OPTION_SUFFIX.length());
                    if (!ids().contains(id)) {
                        problems.add("-A%s: %s".formatted(entry.getKey(), unknownIdMessage(id)));
                    } else if (entry.getValue() == null || FrontendPolicy.parse(entry.getValue()).isEmpty()) {
                        problems.add(("-A%s=%s: the value must be 'all' or 'explicit'.%n"
                                + "Suggested fix: use -A%s=all or -A%s=explicit")
                                .formatted(entry.getKey(), entry.getValue(), entry.getKey(), entry.getKey()));
                    }
                });
        return problems;
    }
}
