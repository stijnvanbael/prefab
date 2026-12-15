package com.example.catalog;

import be.appify.prefab.test.IntegrationTest;
import benchmark.support.Api;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class BookEjectAcceptanceTest {
    @Autowired
    MockMvc mockMvc;

    @Test
    void theApiBehavesAsBefore() throws Exception {
        var api = new Api(mockMvc);
        var id = api.create("/books", """
                {"title": "Dune", "author": "Frank Herbert", "isbn": "978-0441013593", "publicationYear": 1965}
                """);

        api.get("/books/{id}", id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.title").value("Dune"))
                .andExpect(jsonPath("$.publicationYear").value(1965));
        api.get("/books/{id}", "does-not-exist").andExpect(status().isNotFound());
    }

    @Test
    void theBuildNoLongerRunsTheAnnotationProcessor() throws IOException {
        assertThat(Files.readString(Path.of("pom.xml"))).doesNotContain("prefab-annotation-processor");
    }

    @Test
    void whatWasGeneratedIsPlainSourceCode() throws IOException {
        assertThat(sources("BookController.java")).as("controller in src/main/java").isNotEmpty();
        assertThat(sources("BookService.java")).as("service in src/main/java").isNotEmpty();
        assertThat(sources("BookRepository.java")).as("repository in src/main/java").isNotEmpty();
        try (Stream<Path> migrations = Files.list(Path.of("src/main/resources/db/migration"))) {
            assertThat(migrations.filter(file -> file.toString().endsWith(".sql"))).as("migration in resources").isNotEmpty();
        }
    }

    private static List<Path> sources(String name) throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            return files.filter(file -> file.getFileName().toString().equals(name)).toList();
        }
    }
}
