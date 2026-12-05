package be.appify.prefab.core.spring;

import be.appify.prefab.core.api.PrefabApi;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Prefab's implementation of Spring Data's {@link Page}, returned by generated list endpoints and their test clients.
 * It has its own name so that it is never confused with the Spring Data type it implements.
 * <p>
 * Its shape is the JSON that generated list endpoints return (Spring Data's {@code PagedModel}): the content and the
 * page metadata. That JSON carries no sort, so a {@code PrefabPage} reports {@link Sort#unsorted()}, and so do the
 * pageables it derives. To keep a sort while paging, call {@link Pageable#next()} on the pageable you requested the
 * page with.
 *
 * @param content
 *         the content of the page
 * @param page
 *         the metadata of the page
 * @param <T>
 *         the type of the content
 */
@PrefabApi
public record PrefabPage<T>(
        List<T> content,
        PageMetadata page
) implements Page<T> {

    /**
     * Creates a page.
     *
     * @param content
     *         the content of the page
     * @param page
     *         the metadata of the page
     */
    public PrefabPage {
        content = List.copyOf(Objects.requireNonNull(content, "content must not be null"));
        Objects.requireNonNull(page, "page must not be null");
    }

    @Override
    public int getTotalPages() {
        return page.totalPages();
    }

    @Override
    public long getTotalElements() {
        return page.totalElements();
    }

    @Override
    public int getNumber() {
        return page.number();
    }

    @Override
    public int getSize() {
        return page.size();
    }

    @Override
    public int getNumberOfElements() {
        return content.size();
    }

    @Override
    public List<T> getContent() {
        return content;
    }

    @Override
    public boolean hasContent() {
        return !content.isEmpty();
    }

    @Override
    public Sort getSort() {
        return Sort.unsorted();
    }

    @Override
    public boolean isFirst() {
        return !hasPrevious();
    }

    @Override
    public boolean isLast() {
        return !hasNext();
    }

    @Override
    public boolean hasNext() {
        return getNumber() + 1 < getTotalPages();
    }

    @Override
    public boolean hasPrevious() {
        return getNumber() > 0;
    }

    @Override
    public Pageable getPageable() {
        return pageable(getNumber());
    }

    @Override
    public Pageable nextPageable() {
        return hasNext() ? pageable(getNumber() + 1) : Pageable.unpaged();
    }

    @Override
    public Pageable previousPageable() {
        return hasPrevious() ? pageable(getNumber() - 1) : Pageable.unpaged();
    }

    // A size of 0 only comes from an unpaged request: there is no page request to derive from it.
    private Pageable pageable(int number) {
        return getSize() > 0 ? PageRequest.of(number, getSize(), getSort()) : Pageable.unpaged();
    }

    @Override
    public <U> PrefabPage<U> map(Function<? super T, ? extends U> converter) {
        return new PrefabPage<>(content.stream().<U>map(converter).toList(), page);
    }

    @Override
    public Iterator<T> iterator() {
        return content.iterator();
    }

    /**
     * The metadata of a page, named and shaped like the {@code page} object of Spring Data's {@code PagedModel}.
     *
     * @param size
     *         the requested number of elements per page, or the number of elements of an unpaged result
     * @param number
     *         the zero-based number of the page
     * @param totalElements
     *         the number of elements on all pages
     * @param totalPages
     *         the number of pages
     */
    public record PageMetadata(int size, int number, long totalElements, int totalPages) {

        /**
         * Creates page metadata.
         *
         * @param size
         *         the requested number of elements per page, or the number of elements of an unpaged result
         * @param number
         *         the zero-based number of the page
         * @param totalElements
         *         the number of elements on all pages
         * @param totalPages
         *         the number of pages
         * @throws IllegalArgumentException
         *         when a value is negative
         */
        public PageMetadata {
            requireNotNegative("size", size);
            requireNotNegative("number", number);
            requireNotNegative("totalElements", totalElements);
            requireNotNegative("totalPages", totalPages);
        }

        private static void requireNotNegative(String name, long value) {
            if (value < 0) {
                throw new IllegalArgumentException("%s must not be negative, but was %d".formatted(name, value));
            }
        }
    }
}
