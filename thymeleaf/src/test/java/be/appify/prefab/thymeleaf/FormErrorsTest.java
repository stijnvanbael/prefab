package be.appify.prefab.thymeleaf;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.junit.jupiter.api.Test;

class FormErrorsTest {
    private static final jakarta.validation.Validator VALIDATOR =
            Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void namesTheInputOfARecordPropertyAndOfARowOfAList() {
        var violations = VALIDATOR.validate(new Form("", new Detail("x".repeat(5)), List.of(new Row(1), new Row(0)),
                List.of("ok", "")));

        var errors = FormErrors.of(violations);

        assertThat(errors).containsOnlyKeys("title", "detail.note", "rows[1].amount", "tags[1]");
        assertThat(errors.get("title")).containsExactly("must not be blank");
    }

    @Test
    void dropsTheMethodAndParameterOfAValidatedServiceCall() throws Exception {
        var method = Service.class.getMethod("create", Form.class);
        var violations = VALIDATOR.forExecutables().validateParameters(new Service(), method,
                new Object[] {new Form("", new Detail("ok"), List.of(), List.of())});

        assertThat(FormErrors.of(violations)).containsOnlyKeys("title");
    }

    record Form(@NotBlank String title, @Valid Detail detail, @Valid List<Row> rows, List<@NotBlank String> tags) {
    }

    record Detail(@Size(max = 3) String note) {
    }

    record Row(@Positive int amount) {
    }

    static class Service {
        public String create(@Valid Form request) {
            return "id";
        }

    }
}
