package be.appify.prefab.processor;

import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class PrefabConfigurationTest {

    @ParameterizedTest(name = "option={0}, Micrometer on classpath={1} -> observations={2}")
    @CsvSource(nullValues = "none", value = {
            "none,  true,  true",
            "none,  false, false",
            "'',    true,  true",
            "true,  true,  true",
            "true,  false, true",
            "false, true,  false",
            "false, false, false",
            "FALSE, true,  false",
    })
    void observationsFollowTheOptionAndFallBackToTheClasspath(
            String option,
            boolean micrometerOnClasspath,
            boolean expected
    ) {
        var options = option == null
                ? Map.<String, String>of()
                : Map.of(PrefabConfiguration.OBSERVATIONS_ENABLED_OPTION, option);

        var configuration = new PrefabConfiguration(options, micrometerOnClasspath);

        assertThat(configuration.observationsEnabled()).isEqualTo(expected);
    }
}
