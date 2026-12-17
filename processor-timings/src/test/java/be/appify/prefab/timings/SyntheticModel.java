package be.appify.prefab.timings;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Writes a model that exercises the processor the way a large application does: half of the aggregates are roots with
 * filters (equality, full text, range), an autocomplete, a reference to the previous root, updates and an overview
 * view; the other half are children of a root that are created by an event of their parent.
 *
 * <p>The sources are generated instead of committed: 200 aggregates would be 600 files of noise in the repository, and
 * the size is a parameter of the build.
 */
final class SyntheticModel {
    private static final String PACKAGE = "synthetic";

    private SyntheticModel() {
    }

    /**
     * Writes the model.
     *
     * @param directory  the source root
     * @param aggregates the number of aggregates; even positions are roots, odd positions are their children
     * @return the written sources
     */
    static List<Path> write(Path directory, int aggregates) {
        var sources = new ArrayList<Path>();
        IntStream.range(0, aggregates).forEach(position -> {
            if (position % 2 == 0) {
                sources.add(write(directory, name(position), root(position)));
                sources.add(write(directory, name(position) + "Registered", registered(position)));
                sources.add(write(directory, name(position) + "Overview", overview(position)));
            } else {
                sources.add(write(directory, name(position), child(position)));
            }
        });
        return sources;
    }

    private static String name(int position) {
        return "Item%03d".formatted(position);
    }

    private static Path write(Path directory, String type, String source) {
        try {
            var file = directory.resolve(PACKAGE).resolve(type + ".java");
            Files.createDirectories(file.getParent());
            return Files.writeString(file, source);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write synthetic source " + type, e);
        }
    }

    private static String root(int position) {
        var type = name(position);
        var related = position > 0;
        var previous = name(position - 2);
        return """
                package %1$s;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.Decimal;
                import be.appify.prefab.core.annotations.operation.Autocomplete;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Delete;
                import be.appify.prefab.core.annotations.operation.Filter;
                import be.appify.prefab.core.annotations.operation.GetById;
                import be.appify.prefab.core.annotations.operation.GetList;
                import be.appify.prefab.core.annotations.operation.SortOrder;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.annotations.rest.RestEndpoint;
                import be.appify.prefab.core.audit.AuditInfo;
                import be.appify.prefab.core.service.Reference;
                import jakarta.validation.constraints.NotBlank;
                import jakarta.validation.constraints.NotNull;
                import jakarta.validation.constraints.Positive;
                import jakarta.validation.constraints.Size;
                import java.math.BigDecimal;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                import static be.appify.prefab.core.annotations.operation.Filter.Operator.EQUAL;
                import static be.appify.prefab.core.annotations.operation.Filter.Operator.FULL_TEXT;
                import static be.appify.prefab.core.annotations.operation.Filter.Operator.GREATER_THAN_OR_EQUAL;
                import static be.appify.prefab.core.annotations.operation.Filter.Operator.LESS_THAN_OR_EQUAL;

                @Aggregate
                @GetById
                @GetList(sorted = @SortOrder(property = "name"))
                @Delete
                public record %2$s(
                        @Id Reference<%2$s> id,
                        @Version long version,
                        @NotBlank @Size(max = 255) @Filter(operator = FULL_TEXT, parameter = "query") String name,
                        @NotBlank @Size(max = 100) @Filter(operator = EQUAL) @Autocomplete String brand,%3$s
                        @NotNull @Positive @Decimal(precision = 12, scale = 2)
                        @Filter(operator = GREATER_THAN_OR_EQUAL)
                        @Filter(operator = LESS_THAN_OR_EQUAL) BigDecimal price,
                        AuditInfo audit
                ) {
                    @Create
                    public %2$s(String name, String brand,%4$s BigDecimal price) {
                        this(Reference.create(), 0L, name, brand,%5$s price, new AuditInfo());
                    }

                    @Update
                    public %2$s rename(String name) {
                        return new %2$s(id, version, name, brand,%6$s price, audit);
                    }

                    @RestEndpoint(path = "/price")
                    @Update
                    public %2$s reprice(BigDecimal price) {
                        return new %2$s(id, version, name, brand,%6$s price, audit);
                    }
                }
                """.formatted(PACKAGE, type,
                related ? "\n        @NotNull @Filter(operator = EQUAL) Reference<%s> related,".formatted(previous) : "",
                related ? " Reference<%s> related,".formatted(previous) : "",
                related ? " related," : "",
                related ? " related," : "");
    }

    private static String registered(int position) {
        return """
                package %1$s;

                import be.appify.prefab.core.annotations.Event;
                import be.appify.prefab.core.annotations.PartitioningKey;
                import be.appify.prefab.core.service.Reference;

                @Event(topic = "synthetic.item-%3$03d-registered")
                public record %2$sRegistered(@PartitioningKey Reference<%2$s> item, String name) {
                }
                """.formatted(PACKAGE, name(position), position);
    }

    private static String overview(int position) {
        return """
                package %1$s;

                import be.appify.prefab.core.annotations.operation.GetList;
                import be.appify.prefab.core.annotations.operation.ViewOf;
                import be.appify.prefab.core.service.Reference;

                @ViewOf(%2$s.class)
                @GetList
                public record %2$sOverview(Reference<%2$s> item, String name, String brand) {
                    public %2$sOverview(%2$s item) {
                        this(item.id(), item.name(), item.brand());
                    }
                }
                """.formatted(PACKAGE, name(position));
    }

    private static String child(int position) {
        var type = name(position);
        var parent = name(position - 1);
        return """
                package %1$s;

                import be.appify.prefab.core.annotations.Aggregate;
                import be.appify.prefab.core.annotations.EventHandler;
                import be.appify.prefab.core.annotations.operation.Create;
                import be.appify.prefab.core.annotations.operation.Delete;
                import be.appify.prefab.core.annotations.operation.GetById;
                import be.appify.prefab.core.annotations.operation.GetList;
                import be.appify.prefab.core.annotations.operation.Parent;
                import be.appify.prefab.core.annotations.operation.SortOrder;
                import be.appify.prefab.core.annotations.operation.Update;
                import be.appify.prefab.core.service.Reference;
                import jakarta.validation.constraints.NotBlank;
                import jakarta.validation.constraints.NotNull;
                import jakarta.validation.constraints.Size;
                import org.springframework.data.annotation.Id;
                import org.springframework.data.annotation.Version;

                @Aggregate
                @GetById
                @GetList(sorted = @SortOrder(property = "label"))
                @Delete
                public record %2$s(
                        @Id Reference<%2$s> id,
                        @Version long version,
                        @Parent @NotNull Reference<%3$s> owner,
                        @NotBlank @Size(max = 100) String label
                ) {
                    @Create
                    public %2$s(@NotNull Reference<%3$s> owner, @NotBlank @Size(max = 100) String label) {
                        this(Reference.create(), 0L, owner, label);
                    }

                    @EventHandler
                    public static %2$s onRegistered(%3$sRegistered event) {
                        return new %2$s(Reference.create(), 0L, event.item(), event.name());
                    }

                    @Update
                    public %2$s relabel(@NotBlank @Size(max = 100) String label) {
                        return new %2$s(id, version, owner, label);
                    }
                }
                """.formatted(PACKAGE, type, parent);
    }
}
