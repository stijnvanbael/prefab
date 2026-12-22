package be.appify.prefab.postgres.spring.data.jdbc;

import org.springframework.data.core.TypeInformation;

import java.util.AbstractList;
import java.util.List;

/**
 * Carries the declared property type across Spring JDBC's column-type-only write boundary.
 * The view delegates to the original list and is never assigned to the aggregate.
 */
final class JsonbList<T> extends AbstractList<T> {
    private final List<T> values;
    private final TypeInformation<?> declaredType;

    JsonbList(List<T> values, TypeInformation<?> declaredType) {
        this.values = values;
        this.declaredType = declaredType;
    }

    TypeInformation<?> declaredType() {
        return declaredType;
    }

    @Override
    public T get(int index) {
        return values.get(index);
    }

    @Override
    public int size() {
        return values.size();
    }

    @Override
    public T set(int index, T element) {
        return values.set(index, element);
    }

    @Override
    public void add(int index, T element) {
        values.add(index, element);
    }

    @Override
    public T remove(int index) {
        return values.remove(index);
    }
}
