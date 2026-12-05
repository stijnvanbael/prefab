package be.appify.prefab.processor.operation;

import be.appify.prefab.core.annotations.Exposure;
import be.appify.prefab.core.annotations.operation.MatchStrategy;
import be.appify.prefab.core.annotations.operation.ScanMode;
import be.appify.prefab.core.api.CallOnly;
import be.appify.prefab.core.api.PrefabApi;
import com.palantir.javapoet.ClassName;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.lang.model.element.Element;

/**
 * One operation of an aggregate or view as a frontend sees it: what it does, the generated service method it
 * delegates to, what it takes and answers with, and who may call it.
 *
 * <p>Operations are immutable and frontend-neutral. They carry no HTTP method, path, tool name or field name; a
 * frontend that needs protocol-specific attributes reads them from the annotation on {@link #source()}.
 */
@PrefabApi
@CallOnly
public sealed interface Operation {

    /**
     * What every operation states, whatever its kind.
     *
     * @param name        an identifier that is unique within the aggregate, such as {@code create}, {@code rename},
     *                    {@code getById} or {@code autocompleteByName}
     * @param description a default description for documentation and tool listings; a frontend may replace it with a
     *                    more specific one
     * @param service     the generated service method the operation delegates to
     * @param input       what a client supplies
     * @param result      what the operation answers with
     * @param access      the access rule from {@code @Security}
     * @param exposure    the resolved exposure: {@link Exposure#PUBLIC} or {@link Exposure#INTERNAL}, never
     *                    {@link Exposure#INHERIT}
     * @param frontends   the frontends declared on the operation itself; empty to inherit the aggregate's selection
     * @param source      the annotated element, for frontends that read protocol-specific annotation attributes
     */
    record Header(
            String name,
            String description,
            ServiceBinding service,
            Input input,
            Result result,
            Access access,
            Exposure exposure,
            Set<String> frontends,
            Element source
    ) {

        /** Copies the selection so that the record stays immutable. */
        public Header {
            frontends = Set.copyOf(frontends);
        }
    }

    /**
     * The state every operation shares.
     *
     * @return the header
     */
    Header header();

    /**
     * Returns the identifier of the operation, unique within its aggregate.
     *
     * @return the name
     */
    default String name() {
        return header().name();
    }

    /**
     * Returns the default description of the operation.
     *
     * @return the description
     */
    default String description() {
        return header().description();
    }

    /**
     * Returns the generated service method the operation delegates to.
     *
     * @return the service binding
     */
    default ServiceBinding service() {
        return header().service();
    }

    /**
     * Returns what a client supplies.
     *
     * @return the input
     */
    default Input input() {
        return header().input();
    }

    /**
     * Returns what the operation answers with.
     *
     * @return the result
     */
    default Result result() {
        return header().result();
    }

    /**
     * Returns the access rule.
     *
     * @return the access rule
     */
    default Access access() {
        return header().access();
    }

    /**
     * Returns the resolved exposure.
     *
     * @return {@link Exposure#PUBLIC} or {@link Exposure#INTERNAL}
     */
    default Exposure exposure() {
        return header().exposure();
    }

    /**
     * Returns the frontends declared on the operation itself.
     *
     * @return the frontend ids; empty when the operation inherits the aggregate's selection
     */
    default Set<String> frontends() {
        return header().frontends();
    }

    /**
     * Returns the annotated element the operation was derived from.
     *
     * @return the constructor, method, field or type that carries the operation annotation
     */
    default Element source() {
        return header().source();
    }

    /**
     * Creates an aggregate; the service answers with its id.
     *
     * @param header    the shared state
     * @param subtype   the polymorphic subtype that is created; absent for a plain aggregate
     * @param lookupKey the key that identifies an existing aggregate when this create declares a paired update;
     *                  absent otherwise
     * @param pairedUpdate the update half of an explicitly paired create-or-update operation; absent otherwise
     */
    record Create(
            Header header,
            Optional<ClassName> subtype,
            Optional<String> lookupKey,
            Optional<PairedUpdate> pairedUpdate
    ) implements Operation {

        /** Preserves the constructor used before paired-update metadata was added. */
        public Create(Header header, Optional<ClassName> subtype, Optional<String> lookupKey) {
            this(header, subtype, lookupKey, Optional.empty());
        }
    }

    /**
     * The update metadata paired with a create, without claiming that a standalone update service method exists.
     *
     * @param command the aggregate method applied when the lookup finds an existing aggregate
     * @param parameters the update-side service parameter roles and names
     * @param input the fields supplied for the update side
     * @param access the update-side access rule
     * @param exposure the resolved update-side exposure
     * @param frontends the update-side frontend selection
     * @param source the annotated update method
     */
    record PairedUpdate(
            String command,
            List<ServiceParameter> parameters,
            Input input,
            Access access,
            Exposure exposure,
            Set<String> frontends,
            Element source
    ) {

        /** Copies collections so the paired metadata remains immutable. */
        public PairedUpdate {
            parameters = List.copyOf(parameters);
            frontends = Set.copyOf(frontends);
        }
    }

    /**
     * Creates an aggregate of an {@code @AsyncCommit} type by publishing an event; the service answers with nothing and
     * the command is accepted.
     *
     * @param header the shared state
     */
    record AsyncCreate(Header header) implements Operation {
    }

    /**
     * Applies a command to an existing aggregate; the service answers with the updated aggregate, or empty when it
     * does not exist.
     *
     * @param header  the shared state
     * @param command the name of the aggregate method that is called
     * @param subtype the polymorphic subtype the command belongs to; absent for a plain aggregate
     */
    record Update(Header header, String command, Optional<ClassName> subtype) implements Operation {
    }

    /**
     * Applies a command by publishing an event; the service answers with the current aggregate.
     *
     * @param header  the shared state
     * @param command the name of the aggregate method that is called
     * @param subtype the polymorphic subtype the command belongs to; absent for a plain aggregate
     */
    record AsyncUpdate(Header header, String command, Optional<ClassName> subtype) implements Operation {
    }

    /**
     * Deletes an aggregate.
     *
     * @param header  the shared state
     * @param command the name of the aggregate method that is called before deleting; absent for a plain delete
     */
    record Delete(Header header, Optional<String> command) implements Operation {
    }

    /**
     * Looks an aggregate up by id; the service answers with it, or empty when it does not exist.
     *
     * @param header the shared state
     */
    record GetById(Header header) implements Operation {
    }

    /**
     * Lists aggregates through the generated query object, which carries paging, sorting and filters.
     *
     * @param header      the shared state
     * @param filters     the filters a client may set
     * @param defaultSort the sort the service applies when a client does not sort
     */
    record GetList(Header header, List<FilterSpec> filters, List<SortSpec> defaultSort) implements Operation {

        /** Copies the lists so that the record stays immutable. */
        public GetList {
            filters = List.copyOf(filters);
            defaultSort = List.copyOf(defaultSort);
        }
    }

    /**
     * Downloads the content of a binary field.
     *
     * @param header the shared state
     * @param field  the name of the binary field
     */
    record Download(Header header, String field) implements Operation {
    }

    /**
     * Streams values or events of an aggregate to a client. The service method only checks that the aggregate exists;
     * the stream itself comes from the aggregate method (pull) or from the generated publisher (push).
     *
     * @param header    the shared state
     * @param mode      whether values are pulled from an aggregate method or pushed by an event handler
     * @param method    the name of the annotated aggregate method
     * @param event     the name of the event a frontend sends with each value
     * @param terminal  the name of the event field that closes the stream; blank when the stream never closes by itself
     * @param publisher the generated transport-neutral publisher that frontends subscribe to; present for
     *                  {@link StreamMode#PUSH} only
     */
    record Streaming(
            Header header,
            StreamMode mode,
            String method,
            String event,
            String terminal,
            Optional<ClassName> publisher
    ) implements Operation {

        /** How the values of a stream are produced. */
        @PrefabApi
        public enum StreamMode {
            /** An aggregate method returns a {@code Stream} or {@code Flux} that the frontend consumes. */
            PULL,
            /** An {@code @EventHandler @ByReference} method pushes each event to the connected clients. */
            PUSH
        }
    }

    /**
     * Suggests distinct values of a field that start with, or contain, a search term.
     *
     * @param header        the shared state
     * @param field         the name of the field
     * @param scanMode      whether the term must be at the start of a value or anywhere in it
     * @param matchStrategy how the term is compared to a value
     * @param limit         the default number of suggestions
     */
    record Autocomplete(Header header, String field, ScanMode scanMode, MatchStrategy matchStrategy, int limit)
            implements Operation {
    }

    /**
     * Reads a {@code @ViewOf} view of an aggregate.
     *
     * @param header  the shared state
     * @param view    the view type
     * @param mode    whether the view is looked up by id or listed
     * @param filters the filters of a listed view
     */
    record ViewQuery(Header header, ClassName view, ViewMode mode, List<FilterSpec> filters) implements Operation {

        /** Copies the filters so that the record stays immutable. */
        public ViewQuery {
            filters = List.copyOf(filters);
        }

        /** How a view is read. */
        @PrefabApi
        public enum ViewMode {
            /** One view by the id of its aggregate. */
            BY_ID,
            /** A page of views. */
            LIST
        }
    }

    /**
     * A command of a {@code ViewCommands} type or a create form: the write side of a view.
     *
     * @param header   the shared state
     * @param commands the command type that implements the operation
     * @param kind     whether the command creates, updates or deletes
     */
    record ViewCommand(Header header, ClassName commands, CommandKind kind) implements Operation {

        /** What a view command does to its aggregate. */
        @PrefabApi
        public enum CommandKind {
            /** Creates an aggregate. */
            CREATE,
            /** Updates an aggregate. */
            UPDATE,
            /** Deletes an aggregate. */
            DELETE
        }
    }
}
