package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import be.appify.prefab.core.problem.ConflictException;
import be.appify.prefab.core.service.Reference;
import be.appify.prefab.thymeleaf.fixture.Booking;
import be.appify.prefab.thymeleaf.fixture.Category;
import be.appify.prefab.thymeleaf.fixture.CategoryEditor;
import be.appify.prefab.thymeleaf.fixture.CategoryForm;
import be.appify.prefab.thymeleaf.fixture.Product;
import be.appify.prefab.thymeleaf.fixture.application.CategoryQuery;
import be.appify.prefab.thymeleaf.fixture.application.CreateBookingRequest;
import be.appify.prefab.thymeleaf.fixture.application.CreateProductRequest;
import be.appify.prefab.thymeleaf.fixture.application.ProductVariantQuery;
import be.appify.prefab.thymeleaf.fixture.application.ProductChangeImageRequest;
import be.appify.prefab.thymeleaf.fixture.application.ProductRenameRequest;
import be.appify.prefab.thymeleaf.fixture.application.ProductRepriceRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class FormScreenTest {
    private ScreenFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new ScreenFixture();
        when(fixture.variants.getList(any(ProductVariantQuery.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 5), 0));
        when(fixture.categories.getList(any(CategoryQuery.class))).thenReturn(new PageImpl<>(
                List.of(new Category(new Reference<>("cat-1"), 0, "Tools"),
                        new Category(new Reference<>("cat-2"), 0, "Toys")),
                PageRequest.of(0, 200), 2));
    }

    // ---- create ----

    @Test
    void showsTheCreateFormWithAnInputPerFieldOfTheRequest() throws Exception {
        var result = perform(get("/ui/products/new"));

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(content(result))
                .contains("<h1>New product</h1>", "action=\"/ui/products/new\"", "method=\"post\"")
                .contains("name=\"name\"", "name=\"brand\"", "name=\"category\"", "name=\"price\"")
                // the request limits a price to 4 decimals, so the input steps by the same amount
                .contains("type=\"number\"", "step=\"0.0001\"")
                .contains("maxlength=\"255\"")
                .doesNotContain("internalNote", "multipart/form-data");
    }

    @Test
    void marksRequiredInputsAndShowsTheHelpOfADocumentedField() throws Exception {
        assertThat(content(perform(get("/ui/products/new"))))
                .contains("required=\"required\"")
                .contains("The name shown in the catalog");
    }

    @Test
    void offersTheCategoriesTheUserMayListAsTheChoicesOfAReference() throws Exception {
        assertThat(content(perform(get("/ui/products/new"))))
                .contains("<select id=\"field-category\" name=\"category\"")
                .contains("<option value=\"cat-1\">Tools</option>", "<option value=\"cat-2\">Toys</option>");
    }

    @Test
    void asksForTheIdWhenTheReferencedAggregateCannotBeListed() throws Exception {
        when(fixture.categories.getList(any(CategoryQuery.class))).thenThrow(new AccessDeniedException("no"));

        assertThat(content(perform(get("/ui/products/new"))))
                .contains("<input id=\"field-category\" name=\"category\" type=\"text\"")
                .doesNotContain("<select id=\"field-category\"");
    }

    @Test
    void createsTheAggregateAndRedirectsToItsDetailScreenWithAFlashMessage() throws Exception {
        when(fixture.products.create(any(CreateProductRequest.class))).thenReturn("p-9");

        var result = perform(post("/ui/products/new")
                .param("name", "Anvil").param("brand", "Acme").param("category", "cat-1").param("price", "12.50"));

        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/ui/products/p-9");
        assertThat(result.getFlashMap().get("flash")).isEqualTo(new FlashMessage("Product created."));
        var request = ArgumentCaptor.forClass(CreateProductRequest.class);
        verify(fixture.products).create(request.capture());
        assertThat(request.getValue().name()).isEqualTo("Anvil");
        assertThat(request.getValue().category()).isEqualTo("cat-1");
        assertThat(request.getValue().price()).isEqualByComparingTo(new BigDecimal("12.50"));
    }

    @Test
    void showsTheFlashMessageOnceOnTheScreenItRedirectsTo() throws Exception {
        when(fixture.products.getById("p-9")).thenReturn(Optional.of(
                new Product(new Reference<>("p-9"), 0, "Anvil", "Acme", new Reference<>("cat-1"),
                        new BigDecimal("12.50"), null, null)));

        var result = fixture.mvc.perform(get("/ui/products/p-9").flashAttr("flash", new FlashMessage("Product created.")))
                .andReturn();

        assertThat(content(result)).contains("role=\"status\"", "Product created.");
    }

    @Test
    void showsEveryServerSideProblemNextToItsInputAndKeepsWhatWasTyped() throws Exception {
        var result = perform(post("/ui/products/new")
                .param("name", "").param("brand", "Acme").param("category", "cat-1").param("price", "abc"));

        assertThat(result.getResponse().getStatus()).isEqualTo(422);
        assertThat(content(result))
                .contains("The form could not be saved")
                .contains("value=\"Acme\"")
                .contains("value=\"abc\"")
                .contains("Enter a valid number.")
                .contains("aria-invalid=\"true\"")
                .contains("<option value=\"cat-1\" selected=\"selected\">Tools</option>")
                .contains("href=\"#field-price\"");
        verify(fixture.products, never()).create(any());
    }

    @Test
    void reportsAMissingRequiredValueAgainstItsInput() throws Exception {
        var result = perform(post("/ui/products/new")
                .param("name", "").param("brand", "Acme").param("category", "cat-1").param("price", "1"));

        assertThat(result.getResponse().getStatus()).isEqualTo(422);
        assertThat(content(result)).contains("must not be blank");
    }

    @Test
    void showsTheMessageOfAConflictAsAProblemOfTheWholeForm() throws Exception {
        when(fixture.products.create(any(CreateProductRequest.class)))
                .thenThrow(new ConflictException("A product with that name exists"));

        var result = perform(post("/ui/products/new")
                .param("name", "Anvil").param("brand", "Acme").param("category", "cat-1").param("price", "1"));

        assertThat(result.getResponse().getStatus()).isEqualTo(409);
        assertThat(content(result)).contains("A product with that name exists").contains("value=\"Anvil\"");
    }

    // ---- nested records, lists, enums, dates and files ----

    @Test
    void offersInputsForNestedRecordsListsEnumsDatesAndBooleans() throws Exception {
        var html = content(perform(get("/ui/bookings/new")));

        assertThat(html)
                .contains("<fieldset id=\"field-address\"", "name=\"address.street\"", "name=\"address.city\"")
                .contains("name=\"tags[0]\"", "name=\"rooms[0].number\"", "name=\"rooms[0].beds\"")
                .contains("<option value=\"HIGH\">High</option>")
                .contains("type=\"date\"", "name=\"arrival\"", "type=\"datetime-local\"", "name=\"checkIn\"")
                .contains("type=\"email\"", "type=\"checkbox\"", "name=\"vegetarian\"")
                .contains("name=\"_add\" value=\"rooms\"")
                .contains("min=\"1\"")
                .doesNotContain("passport");
    }

    @Test
    void bindsNestedRecordsListsEnumsAndDatesAndDropsEmptyRows() throws Exception {
        when(fixture.bookings.create(any(CreateBookingRequest.class))).thenReturn("b-1");

        var result = perform(post("/ui/bookings/new")
                .param("guest", "Ada").param("email", "ada@example.org").param("priority", "HIGH")
                .param("arrival", "2026-12-24").param("checkIn", "2026-12-24T15:30")
                .param("address.street", "1 Main St").param("address.city", "Ghent")
                .param("tags[0]", "vip").param("tags[1]", "").param("tags[2]", "late")
                .param("rooms[0].number", "101").param("rooms[0].beds", "2")
                .param("rooms[1].number", "").param("rooms[1].beds", "")
                .param("vegetarian", "true"));

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/ui/bookings/b-1");
        var request = ArgumentCaptor.forClass(CreateBookingRequest.class);
        verify(fixture.bookings).create(request.capture());
        var booking = request.getValue();
        assertThat(booking.priority()).isEqualTo(Booking.Priority.HIGH);
        assertThat(booking.arrival()).isEqualTo(LocalDate.of(2026, 12, 24));
        assertThat(booking.checkIn()).hasToString("2026-12-24T15:30");
        assertThat(booking.address()).isEqualTo(new Booking.Address("1 Main St", "Ghent"));
        assertThat(booking.tags()).containsExactly("vip", "late");
        assertThat(booking.rooms()).containsExactly(new Booking.Room("101", 2));
        assertThat(booking.vegetarian()).isTrue();
    }

    @Test
    void lineUpTheErrorsOfNestedFieldsAndRowsWithTheirInputs() throws Exception {
        var result = perform(post("/ui/bookings/new")
                .param("guest", "Ada").param("priority", "HIGH").param("arrival", "2026-12-24")
                .param("address.street", "1 Main St").param("address.city", "")
                .param("rooms[0].number", "").param("rooms[0].beds", "")
                .param("rooms[1].number", "").param("rooms[1].beds", "0")
                .param("rooms[2].number", "102").param("rooms[2].beds", "2"));

        var html = content(result);
        assertThat(result.getResponse().getStatus()).isEqualTo(422);
        assertThat(html).contains("href=\"#field-address-city\"");
        // the empty first row was dropped, so the invalid row is now the first one and the valid one the second
        assertThat(html).contains("href=\"#field-rooms-0-number\"", "href=\"#field-rooms-0-beds\"")
                .contains("value=\"102\"")
                .doesNotContain("href=\"#field-rooms-1-");
        verify(fixture.bookings, never()).create(any());
    }

    @Test
    void addsARowWithoutSavingOrValidating() throws Exception {
        var result = perform(post("/ui/bookings/new")
                .param("guest", "").param("rooms[0].number", "101").param("rooms[0].beds", "2")
                .param("_rows:rooms", "2").param("_add", "rooms"));

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(content(result)).contains("name=\"rooms[0].number\"", "value=\"101\"", "name=\"rooms[2].number\"")
                .doesNotContain("The form could not be saved");
        verify(fixture.bookings, never()).create(any());
    }

    @Test
    void usesTheMultipartEncodingOnlyWhenTheFormHasAFileInput() throws Exception {
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(product()));

        assertThat(content(perform(get("/ui/products/p-1/change-image"))))
                .contains("enctype=\"multipart/form-data\"", "type=\"file\"", "name=\"image\"",
                        "accept=\"image/png,image/jpeg\"");
    }

    @Test
    void handsAnUploadedFileToTheServiceAsABinaryUpload() throws Exception {
        when(fixture.products.changeImage(eq("p-1"), any(ProductChangeImageRequest.class)))
                .thenReturn(Optional.of(product()));

        var result = fixture.mvc.perform(multipart("/ui/products/p-1/change-image")
                .file(new MockMultipartFile("image", "anvil.png", "image/png", "bytes".getBytes()))).andReturn();

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/ui/products/p-1");
        var request = ArgumentCaptor.forClass(ProductChangeImageRequest.class);
        verify(fixture.products).changeImage(eq("p-1"), request.capture());
        assertThat(request.getValue().image().name()).isEqualTo("anvil.png");
        assertThat(request.getValue().image().contentType()).isEqualTo("image/png");
        assertThat(request.getValue().image().size()).isEqualTo(5);
    }

    @Test
    void rejectsAFileThatIsTooLargeOrOfTheWrongType() throws Exception {
        var tooLarge = fixture.mvc.perform(multipart("/ui/products/p-1/change-image")
                .file(new MockMultipartFile("image", "big.png", "image/png", new byte[2048]))).andReturn();
        var wrongType = fixture.mvc.perform(multipart("/ui/products/p-1/change-image")
                .file(new MockMultipartFile("image", "note.txt", "text/plain", "x".getBytes()))).andReturn();

        assertThat(tooLarge.getResponse().getStatus()).isEqualTo(422);
        assertThat(content(tooLarge)).contains("The file is too large. It may be at most 1024 bytes.");
        assertThat(wrongType.getResponse().getStatus()).isEqualTo(422);
        assertThat(content(wrongType)).contains("This type of file is not accepted. Use one of: image/png, image/jpeg.");
        verify(fixture.products, never()).changeImage(any(), any());
    }

    @Test
    void rejectsAFormWithoutTheRequiredFile() throws Exception {
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(product()));
        var result = fixture.mvc.perform(multipart("/ui/products/p-1/change-image")).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(422);
        verify(fixture.products, never()).changeImage(any(), any());
    }

    // ---- update, actions and delete ----

    @Test
    void prefillsAnUpdateFormWithTheCurrentValuesButNeverWithAnOmittedField() throws Exception {
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(product()));

        var html = content(perform(get("/ui/products/p-1/rename")));

        assertThat(html)
                .contains("<h1>Product: rename</h1>", "action=\"/ui/products/p-1/rename\"")
                .contains("value=\"Anvil\"", "value=\"Acme\"", "maxlength=\"80\"")
                .contains("href=\"/ui/products/p-1\"")
                .doesNotContain("secret");
    }

    @Test
    void updatesTheAggregateAndRedirectsToItsDetailScreen() throws Exception {
        when(fixture.products.rename(eq("p-1"), any(ProductRenameRequest.class))).thenReturn(Optional.of(product()));

        var result = perform(post("/ui/products/p-1/rename").param("name", "Big anvil").param("brand", "Acme"));

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/ui/products/p-1");
        assertThat(result.getFlashMap().get("flash")).isEqualTo(new FlashMessage("Product updated."));
        var request = ArgumentCaptor.forClass(ProductRenameRequest.class);
        verify(fixture.products).rename(eq("p-1"), request.capture());
        assertThat(request.getValue().name()).isEqualTo("Big anvil");
    }

    @Test
    void showsTheUpdateFormAgainWhenTheValuesAreInvalid() throws Exception {
        var result = perform(post("/ui/products/p-1/rename")
                .param("name", "x".repeat(81)).param("brand", "Acme"));

        assertThat(result.getResponse().getStatus()).isEqualTo(422);
        assertThat(content(result)).contains("size must be between 0 and 80").contains("Acme");
        verify(fixture.products, never()).rename(any(), any());
    }

    @Test
    void answersNotFoundWhenTheUpdatedAggregateDoesNotExist() throws Exception {
        when(fixture.products.reprice(eq("p-1"), any(ProductRepriceRequest.class))).thenReturn(Optional.empty());

        var result = perform(post("/ui/products/p-1/reprice").param("price", "5"));

        assertThat(result.getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void rendersAnUpdateWithoutInputAsAnActionOnTheDetailScreen() throws Exception {
        when(fixture.products.getById("p-1")).thenReturn(Optional.of(product()));

        assertThat(content(perform(get("/ui/products/p-1"))))
                .contains("<form method=\"post\" action=\"/ui/products/p-1/clear-note\">")
                .contains(">Clear note</button>")
                .contains("<a href=\"/ui/products/p-1/rename\">Rename</a>")
                .contains("<a href=\"/ui/products/p-1/delete\">Delete</a>");
    }

    @Test
    void runsAnActionAndRedirectsWithAFlashMessage() throws Exception {
        when(fixture.products.clearNote("p-1")).thenReturn(Optional.of(product()));

        var result = perform(post("/ui/products/p-1/clear-note"));

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/ui/products/p-1");
        assertThat(result.getFlashMap().get("flash")).isEqualTo(new FlashMessage("Product updated."));
    }

    @Test
    void asksForConfirmationBeforeDeletingAndDeletesOnPost() throws Exception {
        assertThat(content(perform(get("/ui/products/p-1/delete"))))
                .contains("<h1>Delete product</h1>", "Are you sure?", "action=\"/ui/products/p-1/delete\"")
                .contains("href=\"/ui/products/p-1\"");
        verify(fixture.products, never()).delete(any());

        var result = perform(post("/ui/products/p-1/delete"));

        verify(fixture.products).delete("p-1");
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/ui/products");
        assertThat(result.getFlashMap().get("flash")).isEqualTo(new FlashMessage("Product deleted."));
    }

    @Test
    void linksTheListScreenToTheCreateForm() throws Exception {
        when(fixture.products.getList(any(be.appify.prefab.thymeleaf.fixture.application.ProductQuery.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertThat(content(perform(get("/ui/products")))).contains("<a href=\"/ui/products/new\">New product</a>");
    }

    // ---- views and view commands ----

    @Test
    void rendersTheCreateFormOfAViewAndRedirectsToTheScreenOfTheAggregate() throws Exception {
        when(fixture.categoryForms.create(any(CategoryForm.class))).thenReturn("cat-9");

        var form = content(perform(get("/ui/category-forms/new")));
        var result = perform(post("/ui/category-forms/new").param("name", "Garden"));

        assertThat(form).contains("<h1>New category</h1>", "name=\"name\"", "maxlength=\"40\"");
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/ui/categories/cat-9");
        assertThat(result.getFlashMap().get("flash")).isEqualTo(new FlashMessage("Category created."));
        verify(fixture.categoryForms).create(new CategoryForm("Garden"));
    }

    @Test
    void validatesTheFormOfAViewLikeAnyOtherForm() throws Exception {
        var result = perform(post("/ui/category-forms/new").param("name", "x".repeat(41)));

        assertThat(result.getResponse().getStatus()).isEqualTo(422);
        verify(fixture.categoryForms, never()).create(any());
    }

    @Test
    void rendersACommandOfAViewCommandsTypeAsAFormAndAConfirmation() throws Exception {
        var form = content(perform(get("/ui/category-editors/cat-1/rename")));
        var rename = perform(post("/ui/category-editors/cat-1/rename").param("name", "Hardware"));
        var confirm = content(perform(get("/ui/category-editors/cat-1/remove")));
        var remove = perform(post("/ui/category-editors/cat-1/remove"));

        assertThat(form).contains("<h1>Category: rename</h1>", "name=\"name\"");
        assertThat(rename.getResponse().getRedirectedUrl()).isEqualTo("/ui/categories/cat-1");
        verify(fixture.categoryEditor).rename("cat-1", new CategoryEditor.Rename("Hardware"));
        assertThat(confirm).contains("Delete category", "action=\"/ui/category-editors/cat-1/remove\"");
        assertThat(remove.getResponse().getRedirectedUrl()).isEqualTo("/ui/categories");
        verify(fixture.categoryEditor).remove("cat-1");
    }

    // ---- child aggregates ----

    @Test
    void createsAChildUnderItsParent() throws Exception {
        when(fixture.variants.create(eq("p-1"), any())).thenReturn("v-1");

        var form = content(perform(get("/ui/products/p-1/product-variants/new")));
        var result = perform(post("/ui/products/p-1/product-variants/new").param("sku", "A-1").param("label", "Red"));

        assertThat(form).contains("action=\"/ui/products/p-1/product-variants/new\"")
                .contains("name=\"sku\"").doesNotContain("name=\"product\"");
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/ui/products/p-1/product-variants/v-1");
    }

    // ---- helpers ----

    private Product product() {
        return new Product(new Reference<>("p-1"), 1, "Anvil", "Acme", new Reference<>("cat-1"),
                new BigDecimal("12.50"), null, "secret");
    }

    private MvcResult perform(MockHttpServletRequestBuilder request) throws Exception {
        return fixture.mvc.perform(request).andReturn();
    }

    private static String content(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString().replaceAll("\\s+", " ");
    }
}
