package be.appify.prefab.processor.thymeleaf;

import be.appify.prefab.processor.operation.FilterSpec;
import be.appify.prefab.processor.operation.Operation;
import be.appify.prefab.processor.operation.OperationField;
import be.appify.prefab.processor.operation.ParentRef;
import com.palantir.javapoet.ClassName;

import javax.lang.model.element.TypeElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Everything the screen controller of one aggregate or view is generated from: the routes, the fields of the result
 * and the operations that become screens. Aggregates and views both reduce to this, so one writer serves both.
 *
 * @param type         the aggregate or view
 * @param service      the generated service the controller calls
 * @param route        the route of the collection; path variables of a parent stay in braces
 * @param singular     the readable name of one item
 * @param plural       the readable name of the collection
 * @param fields       the fields of the result, in record component order
 * @param columns      the names of the fields a list shows
 * @param sortable     the names of the columns the list can be sorted by
 * @param idAccessor   the accessor that answers the id of an item; empty when a view has none
 * @param list         the list operation, when the frontend exposes it
 * @param detail       the get-by-id operation, when the frontend exposes it
 * @param downloads    the downloads the frontend exposes
 * @param filters      the filters of the list
 * @param parent       the parent of a child aggregate
 * @param parentDetail the route of the parent's detail screens, when it has them
 * @param forms        the forms, actions and confirmations of the operations that change something
 * @param displayField the field that names an item to a person, for the choices of a reference input
 * @param itemRoute    where the aggregate behind a view or command type has its screens; empty for an aggregate
 * @param itemAccess   access expression for the aggregate detail screen behind a view or command type
 * @param subject      the readable name of what the forms create, change and delete: the aggregate
 * @param origin       the element the generated file is attributed to
 */
record Screen(
        ClassName type,
        ClassName service,
        String route,
        String singular,
        String plural,
        List<OperationField> fields,
        List<String> columns,
        Set<String> sortable,
        Optional<String> idAccessor,
        Optional<Operation> list,
        Optional<Operation> detail,
        List<Operation.Download> downloads,
        List<FilterSpec> filters,
        Optional<ParentRef> parent,
        Optional<String> parentDetail,
        List<ScreenForm> forms,
        Optional<String> displayField,
        Optional<String> itemRoute,
        Optional<String> itemAccess,
        String subject,
        TypeElement origin
) {

    /**
     * Copies the collections so that the record stays immutable.
     */
    Screen {
        fields = List.copyOf(fields);
        columns = List.copyOf(columns);
        sortable = Set.copyOf(sortable);
        downloads = List.copyOf(downloads);
        filters = List.copyOf(filters);
        forms = List.copyOf(forms);
    }

    ClassName controller() {
        return ClassName.get(type.packageName() + ".infrastructure.thymeleaf", type.simpleName() + "ScreenController");
    }

    /**
     * Whether the aggregate or view gets any screen at all.
     */
    boolean hasScreens() {
        return list.isPresent() || detail.isPresent() || !forms.isEmpty();
    }

    /**
     * Whether the screens show items, which need the id and field accessors.
     */
    boolean showsItems() {
        return list.isPresent() || detail.isPresent();
    }

    /**
     * The form that creates an item, when the screen has exactly one.
     */
    Optional<ScreenForm> createForm() {
        return forms.stream().filter(form -> form.kind() == ScreenForm.Kind.CREATE).findFirst();
    }

    /**
     * The route as a template for {@code Screens.path}: every path variable becomes a placeholder.
     */
    String routeTemplate() {
        return route.replaceAll("\\{[^}]+}", "{}");
    }

    /**
     * The path variables of the route, in order.
     */
    List<String> routeVariables() {
        var variables = new ArrayList<String>();
        var matcher = Pattern.compile("\\{([^}]+)}").matcher(route);
        while (matcher.find()) {
            variables.add(matcher.group(1));
        }
        return variables;
    }
}
