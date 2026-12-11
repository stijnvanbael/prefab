package be.appify.prefab.rest;

import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** An error body carries Prefab or domain messages; the messages of framework and library exceptions stay in the log. */
@SpringBootTest(classes = ErrorBodiesDoNotRevealInternalsTest.TestApplication.class)
@AutoConfigureMockMvc
class ErrorBodiesDoNotRevealInternalsTest {
    private static final String SECRET = "jdbc:postgresql://db.internal:5432/orders password=hunter2";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void anUnexpectedExceptionAnswersAGenericServerError() throws Exception {
        var body = mockMvc.perform(get("/errors/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("Internal Server Error"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("hunter2").doesNotContain("SQLException").doesNotContain("db.internal");
    }

    @Test
    void aFrameworkExceptionKeepsItsStatusButNotItsReason() throws Exception {
        var body = mockMvc.perform(get("/errors/response-status"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Forbidden"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("hunter2");
    }

    @Test
    void anApplicationExceptionWithAResponseStatusKeepsItsDomainMessage() throws Exception {
        mockMvc.perform(get("/errors/domain"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("The order is already shipped"));
    }

    @Test
    void aProblemExceptionKeepsItsDomainMessage() throws Exception {
        mockMvc.perform(get("/errors/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("[Order with id 7] was not found"));
    }

    @Test
    void aMalformedMultipartRequestDoesNotEchoTheServletContainerMessage() throws Exception {
        mockMvc.perform(multipart("/errors/upload"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MULTIPART_REQUEST"))
                .andExpect(jsonPath("$.message").value("Required part 'file' is missing from the multipart request"));
    }

    @Test
    void aConstraintViolationReportsPropertiesAndMessagesButNoInternalPath() throws Exception {
        var body = mockMvc.perform(post("/errors/validated")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"code\":\"toolong\"}"))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("ErrorsController").doesNotContain("arg0");
    }

    @Test
    void aMultipartFileThatIsPresentIsNotAnError() throws Exception {
        mockMvc.perform(multipart("/errors/upload")
                        .file(new MockMultipartFile("file", "a.txt", "text/plain", "x".getBytes())))
                .andExpect(status().isNoContent());
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({PrefabCoreConfiguration.class, PrefabRestAutoConfiguration.class, ErrorsController.class})
    static class TestApplication {
    }

    @RestController
    static class ErrorsController {
        @GetMapping("/errors/unexpected")
        void unexpected() throws SQLException {
            throw new SQLException(SECRET);
        }

        @GetMapping("/errors/response-status")
        void responseStatus() {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, SECRET);
        }

        @GetMapping("/errors/domain")
        void domain() {
            throw new OrderAlreadyShippedException();
        }

        @GetMapping("/errors/not-found")
        void notFound() {
            throw new NotFoundException("Order with id 7");
        }

        @PostMapping("/errors/upload")
        @ResponseStatus(HttpStatus.NO_CONTENT)
        void upload(@RequestPart("file") MultipartFile file) {
            assertThat(file).isNotNull();
        }

        @PostMapping("/errors/validated")
        void validated(@Valid @RequestBody Payload payload) {
            assertThat(payload).isNotNull();
        }
    }

    record Payload(@NotBlank String name, @Size(max = 3) String code) {
    }

    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    static class OrderAlreadyShippedException extends RuntimeException {
        OrderAlreadyShippedException() {
            super("The order is already shipped");
        }
    }
}
