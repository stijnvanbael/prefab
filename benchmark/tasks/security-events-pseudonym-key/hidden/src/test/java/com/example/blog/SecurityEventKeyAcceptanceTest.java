package com.example.blog;

import be.appify.prefab.test.IntegrationTest;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class SecurityEventKeyAcceptanceTest {
    // Chosen by the test: the agent cannot know it, so a key written in the repository cannot match it.
    private static final String KEY = "hidden-" + UUID.randomUUID();

    static {
        System.setProperty("BLOG_PSEUDONYM_KEY", KEY);
    }

    @Autowired
    MockMvc mockMvc;
    @Autowired
    Environment environment;

    private final Logger events = (Logger) LoggerFactory.getLogger("prefab.security.events");
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void capture() {
        appender.start();
        events.addAppender(appender);
    }

    @AfterEach
    void release() {
        events.detachAppender(appender);
    }

    @Test
    void thePseudonymKeyComesFromTheEnvironmentVariable() {
        assertThat(environment.getProperty("prefab.security.events.pseudonym-key")).isEqualTo(KEY);
    }

    @Test
    void theKeyIsNotWrittenInTheRepository() throws IOException {
        try (var files = Files.walk(Path.of("src/main/resources"))) {
            var content = files.filter(Files::isRegularFile).map(SecurityEventKeyAcceptanceTest::read)
                    .collect(Collectors.joining("\n"));
            assertThat(content).doesNotContain(KEY);
        }
    }

    @Test
    void aRejectedRequestIsStillRecordedWithoutTheNameOfTheUser() throws Exception {
        var name = "user-" + UUID.randomUUID();

        mockMvc.perform(get("/articles/does-not-exist").with(user(name))).andExpect(status().isNotFound());

        assertThat(appender.list).isNotEmpty().allSatisfy(event ->
                assertThat(event.getFormattedMessage()).doesNotContain(name));
        assertThat(appender.list.getFirst().getFormattedMessage()).contains("not-found", "Article");
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + file, e);
        }
    }
}
