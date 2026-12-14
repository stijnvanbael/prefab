package test.minimal;

import be.appify.prefab.test.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** Compiles only when the build generated {@code NoteClient} and added its directory as a test source root. */
@IntegrationTest
class NoteIntegrationTest {
    @Autowired
    NoteClient notes;

    @Test
    void createdNoteCanBeRetrieved() throws Exception {
        var id = notes.createNote("remember the milk");

        assertThat(notes.getNoteById(id).text()).isEqualTo("remember the milk");
    }
}
