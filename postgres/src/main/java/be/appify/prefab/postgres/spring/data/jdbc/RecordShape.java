package be.appify.prefab.postgres.spring.data.jdbc;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import org.springframework.data.util.Lazy;

/**
 * The structure of a class as the Postgres mapping layer sees it, computed once per class and kept in a
 * {@link ClassValue}.
 * <p>
 * {@link Class#getRecordComponents()} is not cached by the JDK: every call re-reads the record attribute and allocates
 * new arrays. The converter asks about the same few types for every value it reads or writes, so the answers
 * (components, accessors, canonical constructor, single-value classification) live here and are looked up with a
 * single {@code ClassValue} read. The class is unloaded together with the type it describes.
 * </p>
 * <p>
 * Accessor and constructor {@link MethodHandle}s are resolved on first use, not when the shape is computed, because
 * the mapping context asks about every type it meets, including records the converter never instantiates and that
 * may not be accessible from this package.
 * </p>
 */
final class RecordShape {

    private static final ClassValue<RecordShape> SHAPES = new ClassValue<>() {
        @Override
        protected RecordShape computeValue(Class<?> type) {
            return new RecordShape(type);
        }
    };

    private final Class<?> type;
    private final List<Component> components;
    private final boolean wrapsMultiFieldRecord;
    private final Lazy<MethodHandle> canonicalConstructor;

    private RecordShape(Class<?> type) {
        this.type = type;
        this.components = type.isRecord()
                ? Arrays.stream(type.getRecordComponents()).map(Component::new).toList()
                : List.of();
        this.wrapsMultiFieldRecord = components.size() == 1 && wrapsMultiFieldRecord(components.getFirst().type());
        this.canonicalConstructor = Lazy.of(this::resolveCanonicalConstructor);
    }

    /**
     * Returns the shape of the given class.
     *
     * @param type
     *         any class; non-record classes have a shape without components
     * @return the cached shape
     */
    static RecordShape of(Class<?> type) {
        return SHAPES.get(type);
    }

    /**
     * Whether the described class is a single-field record that ultimately wraps a multi-field record through one or
     * more layers of single-field record wrappers. Such a class must not be treated as a scalar; it expands into
     * multiple columns via the embedded path.
     *
     * @return true if the class is a single-field record whose innermost non-wrapper type is a multi-field record
     */
    boolean wrapsMultiFieldRecord() {
        return wrapsMultiFieldRecord;
    }

    /**
     * Whether the described class is a record with exactly one component.
     *
     * @return true for single-field records
     */
    boolean isSingleFieldRecord() {
        return components.size() == 1;
    }

    /**
     * Whether the described class is a single-field record that is stored as its component value in a single column.
     *
     * @return true for single-field records that do not wrap a multi-field record
     */
    boolean isUnwrappable() {
        return isSingleFieldRecord() && !wrapsMultiFieldRecord;
    }

    /**
     * The components of the described record, in declaration order.
     *
     * @return the components; empty for classes that are not records
     */
    List<Component> components() {
        return components;
    }

    /**
     * The only component of the described single-field record.
     *
     * @return the component
     * @throws IllegalStateException
     *         if the class is not a single-field record
     */
    Component singleComponent() {
        if (!isSingleFieldRecord()) {
            throw new IllegalStateException(type + " is not a single-field record");
        }
        return components.getFirst();
    }

    /**
     * The parameter types of the canonical constructor.
     *
     * @return the component types in declaration order
     */
    Class<?>[] componentTypes() {
        return components.stream().map(Component::type).toArray(Class<?>[]::new);
    }

    /**
     * Invokes the canonical constructor of the described record.
     *
     * @param arguments
     *         one value per component, in declaration order
     * @return the new record
     * @throws IllegalStateException
     *         if the constructor is not accessible or throws
     */
    Object newInstance(Object... arguments) {
        var constructor = canonicalConstructor.get();
        try {
            return (Object) constructor.invokeExact(arguments);
        } catch (Throwable e) {
            throw new IllegalStateException("Cannot invoke the canonical constructor of " + type.getName(), e);
        }
    }

    private MethodHandle resolveCanonicalConstructor() {
        try {
            return MethodHandles.lookup()
                    .unreflectConstructor(type.getDeclaredConstructor(componentTypes()))
                    .asSpreader(Object[].class, components.size())
                    .asType(MethodType.methodType(Object.class, Object[].class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot access the canonical constructor of " + type.getName(), e);
        }
    }

    private static boolean wrapsMultiFieldRecord(Class<?> componentType) {
        var current = componentType;
        while (current.isRecord() && current.getRecordComponents().length == 1) {
            current = current.getRecordComponents()[0].getType();
        }
        return current.isRecord();
    }

    /**
     * A component of a record.
     */
    static final class Component {
        private final String name;
        private final Class<?> type;
        private final Lazy<MethodHandle> accessor;

        private Component(RecordComponent component) {
            this.name = component.getName();
            this.type = component.getType();
            this.accessor = Lazy.of(() -> resolveAccessor(component));
        }

        String name() {
            return name;
        }

        Class<?> type() {
            return type;
        }

        /**
         * Reads this component from a record instance.
         *
         * @param record
         *         an instance of the record that declares this component
         * @return the component value
    XX
         */
        Object read(Object record) {
            var handle = accessor.get();
            try {
                return (Object) handle.invokeExact(record);
            } catch (Throwable e) {
                throw new IllegalStateException(
                        "Cannot read component " + name + " of " + record.getClass().getName(), e);
            }
        }

        private static MethodHandle resolveAccessor(RecordComponent component) {
            try {
                return MethodHandles.lookup()
                        .unreflect(component.getAccessor())
                        .asType(MethodType.methodType(Object.class, Object.class));
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Cannot access component " + component.getName()
                        + " of " + component.getDeclaringRecord().getName(), e);
            }
        }
    }
}
