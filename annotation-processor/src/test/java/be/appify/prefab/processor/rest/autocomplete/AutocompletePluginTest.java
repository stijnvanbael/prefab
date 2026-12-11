package be.appify.prefab.processor.rest.autocomplete;

import be.appify.prefab.processor.PrefabProcessor;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static be.appify.prefab.processor.test.ProcessorTestUtil.generatedSourceContaining;
import static be.appify.prefab.processor.test.ProcessorTestUtil.sourceOf;
import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.google.testing.compile.Compiler.javac;

class AutocompletePluginTest {

    @Test
    void autocompleteGeneratesControllerServiceAndRepositoryMethods() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/autocomplete/source/Product.java"));

        assertThat(compilation).succeeded();

        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.infrastructure.http.ProductController")
                .contentsAsUtf8String()
                .contains("ResponseEntity<List<String>> autocompleteByName(@RequestParam String query,");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.infrastructure.http.ProductController")
                .contentsAsUtf8String()
                .contains("@RequestParam(defaultValue = \"0\") int page,");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.infrastructure.http.ProductController")
                .contentsAsUtf8String()
                .contains("@RequestParam(defaultValue = \"20\") int limit)");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.infrastructure.http.ProductController")
                .contentsAsUtf8String()
                .contains("RequestMethod.GET");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.infrastructure.http.ProductController")
                .contentsAsUtf8String()
                .contains("path = \"/name/autocomplete\"");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.infrastructure.http.ProductController")
                .contentsAsUtf8String()
                .contains("path = \"/brands/search\"");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.infrastructure.http.ProductController")
                .contentsAsUtf8String()
                .contains("return ResponseEntity.ok(service.autocompleteByName(query, page, limit));");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.infrastructure.http.ProductController")
                .contentsAsUtf8String()
                .contains("@RequestParam(defaultValue = \"7\") int limit");

        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.application.ProductService")
                .contentsAsUtf8String()
                .contains("List<String> autocompleteByName(String query)");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.application.ProductService")
                .contentsAsUtf8String()
                .contains("List<String> autocompleteByName(String query, int page, int limit)");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.application.ProductService")
                .contentsAsUtf8String()
                .contains("return autocompleteByName(query, 0, 20);");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.application.ProductService")
                .contentsAsUtf8String()
                .contains("long offset = (long) page * limit;");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.application.ProductService")
                .contentsAsUtf8String()
                .contains("productRepository.autocompleteByName(query, limit, offset)");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.application.ProductService")
                .contentsAsUtf8String()
                .contains("return autocompleteByBrand(query, 0, 7);");

        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.application.ProductRepository")
                .contentsAsUtf8String()
                .contains("@Query(\"SELECT DISTINCT \\\"name\\\" FROM \\\"product\\\" WHERE LOWER(\\\"name\\\") LIKE LOWER(CONCAT('%', :query, '%')) ORDER BY \\\"name\\\" LIMIT :limit OFFSET :offset\")");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.application.ProductRepository")
                .contentsAsUtf8String()
                .contains("@Query(\"SELECT DISTINCT \\\"brand\\\" FROM \\\"product\\\" WHERE LOWER(\\\"brand\\\") LIKE LOWER(CONCAT(:query, '%')) ORDER BY \\\"brand\\\" LIMIT :limit OFFSET :offset\")");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.application.ProductRepository")
                .contentsAsUtf8String()
                .contains("List<String> autocompleteByName(@Param(\"query\") String query, @Param(\"limit\") int limit,");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.application.ProductRepository")
                .contentsAsUtf8String()
                .contains("@Param(\"offset\") long offset);");
        assertThat(compilation)
                .generatedSourceFile("rest.autocomplete.application.ProductRepository")
                .contentsAsUtf8String()
                .contains("List<String> autocompleteByBrand(@Param(\"query\") String query, @Param(\"limit\") int limit,");
    }

    @Test
    void autocompleteGeneratesTestClientMethods() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/autocomplete/source/Product.java"));

        assertThat(compilation).succeeded();
        var clientSource = generatedSourceContaining(compilation, "class ProductClient");

        Assertions.assertTrue(clientSource.contains("List<String> autocompleteByName(String query)"));
        Assertions.assertTrue(clientSource.contains("List<String> autocompleteByName(String query, Pageable pageable)"));
        Assertions.assertTrue(clientSource.contains("List<String> autocompleteByBrand(String query)"));
        Assertions.assertTrue(clientSource.contains("/products/name/autocomplete"));
        Assertions.assertTrue(clientSource.contains("/products/brands/search"));
        Assertions.assertTrue(clientSource.contains("request.queryParam(\"query\", query);"));
        Assertions.assertTrue(clientSource.contains("request.queryParam(\"page\", String.valueOf(pageable.getPageNumber()))"));
        Assertions.assertTrue(clientSource.contains("queryParam(\"limit\", String.valueOf(pageable.getPageSize()))"));
    }


    @Test
    void autocompleteServiceLimitsTheLengthOfTheQuery() {
        var compilation = javac()
                .withProcessors(new PrefabProcessor())
                .compile(sourceOf("rest/autocomplete/source/Product.java"));

        assertThat(compilation).succeeded();

        var service = assertThat(compilation).generatedSourceFile("rest.autocomplete.application.ProductService")
                .contentsAsUtf8String();
        service.contains("InputLimits inputLimits");
        service.contains("inputLimits.requireSearchText(\"query\", query);");
    }
}
