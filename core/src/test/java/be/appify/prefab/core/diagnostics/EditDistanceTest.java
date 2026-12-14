package be.appify.prefab.core.diagnostics;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class EditDistanceTest {

    @ParameterizedTest
    @CsvSource({"limit,limit,0", "limit,limitt,1", "limit,limt,1", "limit,lamit,1", "retries,retry,3", "'',abc,3"})
    void countsTheEdits(String from, String to, int expected) {
        assertThat(EditDistance.between(from, to)).isEqualTo(expected);
    }
}
