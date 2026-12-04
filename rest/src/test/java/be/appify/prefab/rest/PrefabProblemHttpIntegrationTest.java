package be.appify.prefab.rest;

import be.appify.prefab.core.problem.BadRequestException;
import be.appify.prefab.core.problem.ConflictException;
import be.appify.prefab.core.problem.NotFoundException;
import be.appify.prefab.core.spring.PrefabCoreConfiguration;
import java.util.Set;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = PrefabProblemHttpIntegrationTest.TestApplication.class)
@AutoConfigureMockMvc
class PrefabProblemHttpIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void dispatchesServiceErrorsAsCompatibleHttpProblemResponses() throws Exception {
        assertProblem("/problems/not-found", 404, "NOT_FOUND", "[Order with id 1] was not found");
        assertProblem("/problems/conflict", 409, "CONFLICT", "Order already exists");
        assertProblem("/problems/bad-request", 400, "BAD_REQUEST", "Invalid order");
        assertProblem("/problems/constraint-violation", 400, "CONSTRAINT_VIOLATION", "Invalid order");
    }

    private void assertProblem(String path, int statusCode, String code, String message) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().is(statusCode))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string(
                        "{\"code\":\"%s\",\"message\":\"%s\"}".formatted(code, message)));
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({PrefabCoreConfiguration.class, PrefabRestAutoConfiguration.class, ProblemController.class})
    static class TestApplication {
    }

    @RestController
    static class ProblemController {
        @GetMapping("/problems/not-found")
        void notFound() {
            throw new NotFoundException("Order with id 1");
        }

        @GetMapping("/problems/conflict")
        void conflict() {
            throw new ConflictException("Order already exists");
        }

        @GetMapping("/problems/bad-request")
        void badRequest() {
            throw new BadRequestException("Invalid order");
        }

        @GetMapping("/problems/constraint-violation")
        void constraintViolation() {
            throw new ConstraintViolationException("Invalid order", Set.of());
        }
    }
}
