package be.appify.prefab.thymeleaf;

import org.aopalliance.intercept.MethodInvocation;
import org.springframework.expression.Expression;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

final class SpringMethodSecurityScreenAuthorization implements ScreenAuthorization {
    private static final Method AUTHORIZATION_METHOD = authorizationMethod();
    private static final Authentication ANONYMOUS = new AnonymousAuthenticationToken(
            "prefab-thymeleaf", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")));

    private final MethodSecurityExpressionHandler expressionHandler;
    private final MethodInvocation invocation = new AuthorizationInvocation(this);
    private final ConcurrentMap<String, Expression> expressions = new ConcurrentHashMap<>();

    SpringMethodSecurityScreenAuthorization(MethodSecurityExpressionHandler expressionHandler) {
        this.expressionHandler = expressionHandler;
    }

    @Override
    public boolean allows(String expression) {
        var parsed = expressions.computeIfAbsent(expression, expressionHandler.getExpressionParser()::parseExpression);
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return Boolean.TRUE.equals(parsed.getValue(
                expressionHandler.createEvaluationContext(
                        () -> authentication == null ? ANONYMOUS : authentication,
                        invocation),
                Boolean.class));
    }

    private static Method authorizationMethod() {
        try {
            return ScreenAuthorization.class.getMethod("allows", String.class);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("Cannot locate ScreenAuthorization.allows", e);
        }
    }

    private static final class AuthorizationInvocation implements MethodInvocation {
        private final Object target;

        private AuthorizationInvocation(Object target) {
            this.target = target;
        }

        @Override
        public Method getMethod() {
            return AUTHORIZATION_METHOD;
        }

        @Override
        public Object[] getArguments() {
            return new Object[]{""};
        }

        @Override
        public Object proceed() {
            throw new UnsupportedOperationException("Screen authorization does not invoke methods");
        }

        @Override
        public Object getThis() {
            return target;
        }

        @Override
        public AccessibleObject getStaticPart() {
            return AUTHORIZATION_METHOD;
        }
    }
}
