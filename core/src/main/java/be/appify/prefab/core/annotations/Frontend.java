package be.appify.prefab.core.annotations;

/**
 * Ids of the frontends that can expose an aggregate or one of its operations, for use in the {@code frontends}
 * attribute of {@link Aggregate}, the operation annotations and
 * {@link be.appify.prefab.core.annotations.operation.ViewOf}.
 *
 * <p>A frontend is a module that generates an adapter (HTTP controllers, MCP tools, GraphQL fields, screens) on top of
 * the generated application layer. The ids below are the ones Prefab modules use; a third-party frontend declares its
 * own id and applications pass it as a plain string. An id that no frontend on the annotation processor path declares
 * is a compile error that names the module to add.
 *
 * <p>Selecting frontends never exposes an operation that resolves to {@link Exposure#INTERNAL}.
 */
public final class Frontend {
    /** The REST frontend: generated Spring MVC controllers and test clients. */
    public static final String REST = "rest";
    /** The MCP frontend: tools offered to AI agents. Exposes only operations that select it by default. */
    public static final String MCP = "mcp";
    /** The GraphQL frontend. */
    public static final String GRAPHQL = "graphql";
    /** The Thymeleaf frontend: server-rendered screens. */
    public static final String THYMELEAF = "thymeleaf";

    private Frontend() {
    }
}
