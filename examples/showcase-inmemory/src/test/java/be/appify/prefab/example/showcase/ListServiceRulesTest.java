package be.appify.prefab.example.showcase;

import be.appify.prefab.core.problem.BadRequestException;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.example.showcase.catalog.Category;
import be.appify.prefab.example.showcase.catalog.application.CategoryQuery;
import be.appify.prefab.example.showcase.catalog.application.CategoryRepository;
import be.appify.prefab.example.showcase.catalog.application.CategoryService;
import be.appify.prefab.example.showcase.catalog.application.ProductService;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The generated list service applies the default sort, the page size cap and the sortable properties itself, so a
 * frontend that passes the requested paging straight on gets the same rules as REST. The same goes for the maximum
 * length of search and filter text.
 */
@SpringBootTest(properties = {"prefab.list.max-page-size=2", "prefab.input.max-search-length=20"})
@ActiveProfiles("local")
class ListServiceRulesTest {

    @Autowired
    CategoryService categories;

    @Autowired
    ProductService products;

    @Autowired
    CategoryRepository repository;

    @BeforeEach
    void createCategories() {
        repository.deleteAll();
        Stream.of("Tea", "Coffee", "Juice").forEach(name ->
                repository.save(new Category(Reference.create(), 0L, name)));
    }

    @Test
    void getList_withoutSort_appliesTheDefaultSortOfGetList() {
        assertThat(categories.getList(PageRequest.of(0, 10)).map(Category::name)).containsExactly("Coffee", "Juice");
    }

    @Test
    void getList_givenQueryWithoutSort_appliesTheDefaultSortOfGetList() {
        var page = categories.getList(CategoryQuery.newQuery().page(1).pageSize(10));

        assertThat(page.map(Category::name)).containsExactly("Tea");
    }

    @Test
    void getList_givenSort_keepsIt() {
        var page = categories.getList(PageRequest.of(0, 10, Sort.by("name").descending()));

        assertThat(page.map(Category::name)).containsExactly("Tea", "Juice");
    }

    @Test
    void getList_givenLargerPageSize_returnsAtMostTheConfiguredMaximum() {
        var page = categories.getList(PageRequest.of(0, 1000));

        assertThat(page.getSize()).isEqualTo(2);
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    void getList_givenUnpaged_returnsTheFirstPageOfTheMaximumSize() {
        assertThat(categories.getList(Pageable.unpaged()).getContent()).hasSize(2);
    }

    @Test
    void getList_sortingByAPropertyThatIsNotAResponseField_isRejected() {
        var request = PageRequest.of(0, 10, Sort.by("doesNotExist"));

        assertThatThrownBy(() -> categories.getList(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Sorting by 'doesNotExist' is not supported");
    }

    @Test
    void getList_withSearchTextOfTheMaximumLength_isAccepted() {
        var request = PageRequest.of(0, 10);
        var text = "x".repeat(20);

        assertThat(products.getList(request, text, text, null, null, null).getContent()).isEmpty();
    }

    @Test
    void getList_withSearchTextLongerThanTheMaximum_isRejected() {
        var request = PageRequest.of(0, 10);
        var text = "x".repeat(21);

        assertThatThrownBy(() -> products.getList(request, text, null, null, null, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("'query' is longer than the maximum of 20 characters");
    }

    @Test
    void getList_withFilterTextLongerThanTheMaximum_isRejected() {
        var request = PageRequest.of(0, 10);
        var text = "x".repeat(21);

        assertThatThrownBy(() -> products.getList(request, null, text, null, null, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("'brand' is longer than the maximum of 20 characters");
    }

    @Test
    void autocomplete_withQueryLongerThanTheMaximum_isRejected() {
        assertThat(categories.autocompleteByName("x".repeat(20))).isEmpty();

        assertThatThrownBy(() -> categories.autocompleteByName("x".repeat(21)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("'query' is longer than the maximum of 20 characters");
    }
}
