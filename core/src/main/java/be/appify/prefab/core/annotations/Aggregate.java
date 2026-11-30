package be.appify.prefab.core.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Annotate a class to be an aggregate root, a first-class entity in the domain model. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface Aggregate {
    /**
     * The default HTTP exposure for operations declared by this aggregate.
     *
     * @return the default exposure, which is public for backwards compatibility
     */
    Exposure exposure() default Exposure.PUBLIC;

    /**
     * A custom plural form for this aggregate root, used wherever Prefab generates a plural (REST paths, OpenAPI
     * summaries, generated test client method names, log messages). When left empty, the plural is derived
     * automatically via {@code org.javalite.common.Inflector.pluralize(...)}.
     *
     * @return the custom plural form, or an empty string to use the default Inflector-derived plural
     */
    String plural() default "";

    /**
     * Whether Prefab should generate a REST security conformance test for this aggregate.
     *
     * @return {@code false} to opt out of this aggregate's generated security test
     */
    boolean conformanceTest() default true;

    /**
     * The ids of the frontends that expose this aggregate's operations, such as {@link Frontend#REST} or
     * {@link Frontend#MCP}. An operation's own {@code frontends} replace this selection. When empty, every frontend
     * uses its default policy: REST exposes every public operation, MCP only what selects it. Set the default of a
     * frontend with the compiler option {@code -Aprefab.frontend.<id>.default=all|explicit}.
     *
     * @return the frontend ids, or an empty array to use each frontend's default policy
     */
    String[] frontends() default {};
}
