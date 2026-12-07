package be.appify.prefab.rewrite;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeTree;
import org.openrewrite.java.tree.TypeUtils;

/**
 * Migrates the removed static event publication to a bound {@code EventPublisher}.
 *
 * <ul>
 *     <li>{@code publish(event)} of an aggregate that implements {@code PublishesEvents},
 *     {@code PublishesEvents.publishEvent(event)} and {@code DomainEventPublisher.getInstance().publish(event)} become
 *     {@code CREATED.publish(event)}, with {@code private static final EventPublisher<OrderCreated> ORDER_CREATED =
 *     EventPublisher.bind(OrderCreated.class)} added to the enclosing class or record (an existing field of that type
 *     is reused). In an interface or enum, where such a field cannot be added first, the call becomes
 *     {@code EventPublisher.bind(OrderCreated.class).publish(event)}.</li>
 *     <li>{@code implements PublishesEvents} is removed.</li>
 * </ul>
 *
 * <p>A call whose argument is typed as a generic event, as {@code Object} or as an unknown type is left for a hand edit:
 * the publisher must be bound to the event type, which the call does not name.
 */
public class MigrateEventPublishing extends Recipe {
    private static final String PUBLISHES_EVENTS = "be.appify.prefab.core.domain.PublishesEvents";
    private static final String DOMAIN_EVENT_PUBLISHER = "be.appify.prefab.core.domain.DomainEventPublisher";
    private static final String EVENT_PUBLISHER = "be.appify.prefab.core.domain.EventPublisher";
    private static final MethodMatcher AGGREGATE_PUBLISH = new MethodMatcher(PUBLISHES_EVENTS + " publish(Object)", true);
    private static final MethodMatcher STATIC_PUBLISH = new MethodMatcher(PUBLISHES_EVENTS + " publishEvent(Object)");
    private static final MethodMatcher PUBLISHER_PUBLISH =
            new MethodMatcher(DOMAIN_EVENT_PUBLISHER + " publish(Object)", true);
    private static final MethodMatcher GET_INSTANCE = new MethodMatcher(DOMAIN_EVENT_PUBLISHER + " getInstance()");
    /** The API of {@code EventPublisher}, which 0.13 already has; templates need it whatever the classpath holds. */
    private static final String EVENT_PUBLISHER_STUB = """
            package be.appify.prefab.core.domain;
            public final class EventPublisher<E> {
                public static <E> EventPublisher<E> bind(Class<E> type) { return null; }
                public void publish(E event) {}
            }
            """;
    private static final String PUBLISHER_FIELDS = "prefab.eventPublisherFields";

    @Override
    public String getDisplayName() {
        return "Publish events through a bound `EventPublisher`";
    }

    @Override
    public String getDescription() {
        return "Replaces `PublishesEvents.publish`, `PublishesEvents.publishEvent` and "
                + "`DomainEventPublisher.getInstance().publish` with a `static final EventPublisher<E>` field bound to "
                + "the event type, and removes `implements PublishesEvents`.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration declaration, ExecutionContext ctx) {
                var withFields = declaration;
                if (canHoldPrivateField(declaration)) {
                    var fields = publisherFields(declaration);
                    for (var field : fields.added().reversed()) {
                        withFields = addPublisherField(withFields, field);
                    }
                    // Templates of the calls below must see the added fields, so the cursor holds the updated class
                    setCursor(new Cursor(getCursor().getParentOrThrow(), withFields));
                    getCursor().putMessage(PUBLISHER_FIELDS, fields.names());
                }
                var visited = super.visitClassDeclaration(withFields, ctx);
                return withoutPublishesEvents(visited);
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation invocation, ExecutionContext ctx) {
                var visited = super.visitMethodInvocation(invocation, ctx);
                if (!isStaticPublication(visited, getCursor().firstEnclosing(J.ClassDeclaration.class))) {
                    return visited;
                }
                var event = visited.getArguments().getFirst();
                var eventType = boundableType(event);
                if (eventType.isEmpty()) {
                    return visited;
                }
                maybeAddImport(EVENT_PUBLISHER);
                maybeAddEventImport(eventType.get());
                maybeRemoveImport(DOMAIN_EVENT_PUBLISHER);
                maybeRemoveImport(PUBLISHES_EVENTS);
                Map<String, String> names = getCursor().getNearestMessage(PUBLISHER_FIELDS);
                var name = names == null ? null : names.get(eventType.get().getFullyQualifiedName());
                if (name == null) {
                    return template("EventPublisher.bind(" + eventType.get().getClassName() + ".class).publish(#{any()})",
                            eventType.get())
                            .apply(getCursor(), visited.getCoordinates().replace(), event);
                }
                return template(name + ".publish(#{any()})", eventType.get())
                        .apply(getCursor(), visited.getCoordinates().replace(), event);
            }

            /**
             * The code the recipe writes names the event, which the file only imports when the old code did: the
             * argument of {@code publish} can come from a factory, a field or a {@code var}. An event generated from
             * an AVSC file is the typical case, because it lives in the package of its contract. The import is not
             * conditional on a reference, which the check does not find for a nested type; a type of the file's own
             * package or an existing import is left alone.
             */
            private void maybeAddEventImport(JavaType.FullyQualified eventType) {
                maybeAddImport(topLevelName(eventType), false);
            }

            private J.ClassDeclaration addPublisherField(J.ClassDeclaration declaration, PublisherField field) {
                maybeAddEventImport(field.eventType());
                var simpleName = field.eventType().getClassName();
                var code = "private static final EventPublisher<%s> %s = EventPublisher.bind(%s.class);"
                        .formatted(simpleName, field.name(), simpleName);
                return template(code, field.eventType()).apply(new Cursor(getCursor().getParentOrThrow(), declaration),
                        declaration.getBody().getCoordinates().firstStatement());
            }

            private J.ClassDeclaration withoutPublishesEvents(J.ClassDeclaration declaration) {
                var interfaces = declaration.getImplements();
                if (interfaces == null || interfaces.stream().noneMatch(MigrateEventPublishing::isPublishesEvents)
                        || stillPublishes(declaration)) {
                    return declaration;
                }
                maybeRemoveImport(PUBLISHES_EVENTS);
                var remaining = new ArrayList<TypeTree>();
                for (var type : interfaces) {
                    if (!isPublishesEvents(type)) {
                        remaining.add(remaining.isEmpty() ? type.withPrefix(interfaces.getFirst().getPrefix()) : type);
                    }
                }
                if (remaining.isEmpty()) {
                    return declaration.getPadding().withImplements(null);
                }
                return declaration.withImplements(remaining);
            }
        };
    }

    /** Whether a {@code publish} call inherited from {@code PublishesEvents} is left that the recipe could not bind. */
    private static boolean stillPublishes(J.ClassDeclaration owner) {
        var found = new AtomicBoolean();
        new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation invocation, AtomicBoolean result) {
                if (AGGREGATE_PUBLISH.matches(invocation) || isUnresolvedAggregatePublish(invocation, owner)) {
                    result.set(true);
                }
                return super.visitMethodInvocation(invocation, result);
            }
        }.visit(owner.getBody(), found);
        return found.get();
    }

    /** The publisher field of each event type that the class publishes directly, reusing existing fields. */
    private static PublisherFields publisherFields(J.ClassDeclaration owner) {
        var names = new LinkedHashMap<String, String>();
        var added = new ArrayList<PublisherField>();
        for (var eventType : publishedEventTypes(owner)) {
            var fqn = eventType.getFullyQualifiedName();
            if (names.containsKey(fqn)) {
                continue;
            }
            var existing = existingPublisherField(owner, eventType);
            if (existing.isPresent()) {
                names.put(fqn, existing.get());
                continue;
            }
            var name = constantName(eventType.getClassName());
            if (declaresField(owner, name) || names.containsValue(name)) {
                name += "_PUBLISHER";
            }
            names.put(fqn, name);
            added.add(new PublisherField(name, eventType));
        }
        return new PublisherFields(names, added);
    }

    /** Event types of the static publications in the class itself, not in nested or local classes. */
    private static List<JavaType.FullyQualified> publishedEventTypes(J.ClassDeclaration owner) {
        var types = new ArrayList<JavaType.FullyQualified>();
        new JavaIsoVisitor<List<JavaType.FullyQualified>>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration declaration,
                    List<JavaType.FullyQualified> found) {
                return declaration == owner ? super.visitClassDeclaration(declaration, found) : declaration;
            }

            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, List<JavaType.FullyQualified> found) {
                return newClass.getBody() == null ? super.visitNewClass(newClass, found) : newClass;
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation invocation,
                    List<JavaType.FullyQualified> found) {
                if (isStaticPublication(invocation, owner)) {
                    boundableType(invocation.getArguments().getFirst()).ifPresent(found::add);
                }
                return super.visitMethodInvocation(invocation, found);
            }
        }.visit(owner, types);
        return types;
    }

    /**
     * Whether the call publishes through the removed static API. The types of the old API are gone from the classpath
     * once the application depends on the new version, so a call that does not resolve is recognised by its name
     * instead: the recipe must work whether the version in the pom was raised before or by the upgrade.
     *
     * @param enclosing the class that holds the call, whose {@code implements PublishesEvents} gives an unqualified
     *                  {@code publish} its meaning
     */
    private static boolean isStaticPublication(J.MethodInvocation invocation, J.ClassDeclaration enclosing) {
        if (STATIC_PUBLISH.matches(invocation) || isUnresolvedStaticPublish(invocation)) {
            return true;
        }
        if (AGGREGATE_PUBLISH.matches(invocation) || isUnresolvedAggregatePublish(invocation, enclosing)) {
            return invocation.getSelect() == null || invocation.getSelect() instanceof J.Identifier identifier
                    && "this".equals(identifier.getSimpleName());
        }
        return PUBLISHER_PUBLISH.matches(invocation) && invocation.getSelect() instanceof J.MethodInvocation select
                && GET_INSTANCE.matches(select) || isUnresolvedInstancePublish(invocation);
    }

    private static boolean isUnresolvedStaticPublish(J.MethodInvocation invocation) {
        return isUnresolved(invocation) && "publishEvent".equals(invocation.getSimpleName())
                && invocation.getArguments().size() == 1 && isNamed(invocation.getSelect(), "PublishesEvents");
    }

    private static boolean isUnresolvedAggregatePublish(J.MethodInvocation invocation, J.ClassDeclaration enclosing) {
        return enclosing != null && isUnresolved(invocation) && "publish".equals(invocation.getSimpleName())
                && invocation.getArguments().size() == 1
                && enclosing.getImplements() != null
                && enclosing.getImplements().stream().anyMatch(MigrateEventPublishing::isPublishesEvents);
    }

    private static boolean isUnresolvedInstancePublish(J.MethodInvocation invocation) {
        return isUnresolved(invocation) && "publish".equals(invocation.getSimpleName())
                && invocation.getArguments().size() == 1
                && invocation.getSelect() instanceof J.MethodInvocation select
                && "getInstance".equals(select.getSimpleName())
                && select.getArguments().stream().allMatch(J.Empty.class::isInstance)
                && isNamed(select.getSelect(), "DomainEventPublisher");
    }

    /** A call whose method, or the type declaring it, could not be found on the classpath. */
    private static boolean isUnresolved(J.MethodInvocation invocation) {
        var method = invocation.getMethodType();
        return method == null || method.getDeclaringType() instanceof JavaType.Unknown;
    }

    private static boolean isNamed(Expression expression, String simpleName) {
        return expression instanceof J.Identifier identifier && simpleName.equals(identifier.getSimpleName())
                || expression instanceof J.FieldAccess access && simpleName.equals(access.getSimpleName());
    }

    /** The event type a publisher can be bound to: a known, non-generic type other than {@code Object}. */
    private static Optional<JavaType.FullyQualified> boundableType(Expression event) {
        if (!(event.getType() instanceof JavaType.Class type) || event.getType() instanceof JavaType.Parameterized
                || !type.getTypeParameters().isEmpty() || TypeUtils.isObject(type)) {
            return Optional.empty();
        }
        return Optional.of(type);
    }

    private static boolean canHoldPrivateField(J.ClassDeclaration declaration) {
        var kind = declaration.getKind();
        return kind == J.ClassDeclaration.Kind.Type.Class || kind == J.ClassDeclaration.Kind.Type.Record;
    }

    private static Optional<String> existingPublisherField(J.ClassDeclaration owner, JavaType.FullyQualified event) {
        for (Statement statement : owner.getBody().getStatements()) {
            if (statement instanceof J.VariableDeclarations field
                    && field.getType() instanceof JavaType.Parameterized type
                    && TypeUtils.isOfClassType(type, EVENT_PUBLISHER)
                    && type.getTypeParameters().size() == 1
                    && TypeUtils.isOfType(type.getTypeParameters().getFirst(), event)
                    && field.hasModifier(J.Modifier.Type.Static)) {
                return Optional.of(field.getVariables().getFirst().getSimpleName());
            }
        }
        return Optional.empty();
    }

    private static boolean declaresField(J.ClassDeclaration owner, String name) {
        return owner.getBody().getStatements().stream()
                .filter(J.VariableDeclarations.class::isInstance)
                .map(J.VariableDeclarations.class::cast)
                .flatMap(field -> field.getVariables().stream())
                .anyMatch(variable -> variable.getSimpleName().equals(name));
    }

    /** Also true for a name the classpath no longer resolves, which is all that is left once the pom is upgraded. */
    private static boolean isPublishesEvents(TypeTree type) {
        if (TypeUtils.isOfClassType(type.getType(), PUBLISHES_EVENTS)) {
            return true;
        }
        var unresolved = type.getType() == null || type.getType() instanceof JavaType.Unknown;
        return unresolved && type instanceof Expression name && isNamed(name, "PublishesEvents");
    }

    /** {@code OrderCreated} becomes {@code ORDER_CREATED}; the simple name of a nested type is used. */
    static String constantName(String className) {
        var simpleName = className.substring(className.lastIndexOf('.') + 1);
        return simpleName.replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .replaceAll("([A-Z])([A-Z][a-z])", "$1_$2")
                .toUpperCase();
    }

    private static JavaTemplate template(String code, JavaType.FullyQualified eventType) {
        return JavaTemplate.builder(code)
                .contextSensitive()
                .imports(EVENT_PUBLISHER, topLevelName(eventType))
                .javaParser(JavaParser.fromJavaVersion().dependsOn(EVENT_PUBLISHER_STUB, stubOf(eventType)))
                .build();
    }

    /**
     * The type a file imports to name a top-level or nested type: {@code shop.Order} for {@code shop.Order$Created},
     * which the code of the recipe writes as {@code Order.Created}.
     */
    private static String topLevelName(JavaType.FullyQualified type) {
        var packageName = type.getPackageName();
        var topLevel = type.getClassName().split("\\.")[0];
        return packageName.isEmpty() ? topLevel : packageName + "." + topLevel;
    }

    /**
     * A source that declares the event type, so a template can attribute it: the application's own types are not on
     * the template parser's classpath.
     */
    private static String stubOf(JavaType.FullyQualified type) {
        var names = type.getClassName().split("\\.");
        var source = new StringBuilder();
        if (!type.getPackageName().isEmpty()) {
            source.append("package ").append(type.getPackageName()).append(";\n");
        }
        for (var i = 0; i < names.length; i++) {
            source.append(i == 0 ? "public class " : "public static class ").append(names[i]).append(" {");
        }
        source.append("}".repeat(names.length));
        return source.toString();
    }

    private record PublisherField(String name, JavaType.FullyQualified eventType) {
    }

    private record PublisherFields(Map<String, String> names, List<PublisherField> added) {
    }
}
