package be.appify.prefab.processor.thymeleaf;

import be.appify.prefab.processor.CaseUtil;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.thymeleaf.Screens;
import com.palantir.javapoet.ClassName;
import java.util.Locale;
import java.util.Optional;

/**
 * An operation that becomes a form, an action or a confirmation screen, with the path it is served under.
 *
 * @param kind      what the screen does
 * @param operation the operation behind it
 * @param segment   the path below the route of the aggregate: {@code /new} for a create form, {@code /{id}/rename} for
 *                  an operation on one item
 */
record ScreenForm(Kind kind, Operation operation, String segment) {

    /** What a form screen does. */
    enum Kind {
        /** A form that creates an item. */
        CREATE,
        /** A form that updates an item with input. */
        EDIT,
        /** A button that updates an item without input. */
        ACTION,
        /** A confirmation that deletes an item. */
        DELETE
    }

    String name() {
        return operation.name();
    }

    boolean onItem() {
        return kind != Kind.CREATE;
    }

    /** The request record the form fills; empty for an action and a delete. */
    Optional<ClassName> request() {
        return operation.input().type();
    }

    /** The name of the constant that holds the form definition. */
    String constant() {
        return "FORM_" + CaseUtil.toKebabCase(name()).replace('-', '_').toUpperCase(Locale.ROOT);
    }

    /** The path segment of an operation on one item, for example {@code rename}. */
    String command() {
        return CaseUtil.toKebabCase(name());
    }

    String label() {
        return Screens.humanize(name());
    }
}
