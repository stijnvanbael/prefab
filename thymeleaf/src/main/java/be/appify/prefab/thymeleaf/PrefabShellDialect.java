package be.appify.prefab.thymeleaf;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import org.thymeleaf.context.IExpressionContext;
import org.thymeleaf.context.IWebContext;
import org.thymeleaf.dialect.AbstractDialect;
import org.thymeleaf.dialect.IExpressionObjectDialect;
import org.thymeleaf.expression.IExpressionObjectFactory;
import org.thymeleaf.web.servlet.IServletWebRequest;

/**
 * Makes the shell available to every template as {@code #prefab}, so that a page rendered by an application's own
 * controller can use the shared layout without adding anything to its model. Spring Boot adds the dialect to its
 * template engine; an application with its own engine adds it with {@code engine.addDialect(...)}.
 */
public class PrefabShellDialect extends AbstractDialect implements IExpressionObjectDialect {
    /** The name of the expression object in templates. */
    public static final String EXPRESSION_OBJECT = "prefab";

    private final IExpressionObjectFactory factory;

    /**
     * Creates the dialect.
     *
     * @param shell the shell the expression object exposes
     */
    public PrefabShellDialect(PrefabShell shell) {
        super("Prefab shell");
        this.factory = new ShellFactory(shell);
    }

    @Override
    public IExpressionObjectFactory getExpressionObjectFactory() {
        return factory;
    }

    private record ShellFactory(PrefabShell shell) implements IExpressionObjectFactory {
        @Override
        public Set<String> getAllExpressionObjectNames() {
            return Set.of(EXPRESSION_OBJECT);
        }

        @Override
        public Object buildObject(IExpressionContext context, String expressionObjectName) {
            if (context instanceof IWebContext web && web.getExchange().getRequest() instanceof IServletWebRequest request
                    && request.getNativeRequestObject() instanceof HttpServletRequest http) {
                return shell.page(http);
            }
            throw new IllegalStateException("#" + EXPRESSION_OBJECT + " is only available when rendering a web request");
        }

        @Override
        public boolean isCacheable(String expressionObjectName) {
            return false;
        }
    }
}
