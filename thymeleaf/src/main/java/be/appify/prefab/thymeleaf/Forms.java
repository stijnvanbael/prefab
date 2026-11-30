package be.appify.prefab.thymeleaf;

import jakarta.validation.Validator;
import java.util.Optional;

/**
 * Creates the {@link FormPage} of an operation for the generated screen controllers. It holds what every form shares:
 * the view names, the choices of reference inputs and the validator.
 */
public class Forms {
    private final ScreenViews views;
    private final ReferenceChoices choices;
    private final Optional<Validator> validator;

    /**
     * Creates the factory.
     *
     * @param views     resolves the form template of a screen
     * @param choices   offers the aggregates a reference input can choose from
     * @param validator validates submitted request records; empty when Bean Validation is not available, in which case
     *                  only the generated service validates
     */
    public Forms(ScreenViews views, ReferenceChoices choices, Optional<Validator> validator) {
        this.views = views;
        this.choices = choices;
        this.validator = validator;
    }

    /**
     * The form of an operation.
     *
     * @param screen     the fully qualified name of the aggregate or view the form belongs to
     * @param definition what is known about the form besides its request record
     * @param action     the path the form is submitted to
     * @return the page
     */
    public FormPage page(String screen, FormDefinition definition, String action) {
        return new FormPage(views.form(screen), screen, definition, action, choices, validator);
    }
}
