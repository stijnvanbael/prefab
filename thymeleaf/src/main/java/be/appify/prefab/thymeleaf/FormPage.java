package be.appify.prefab.thymeleaf;

import be.appify.prefab.core.problem.BadRequestException;
import be.appify.prefab.core.problem.ConflictException;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.springframework.ui.Model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * One form of one operation, ready to be shown and submitted. It shows the form with the values it was given, and on
 * submit binds the request record, validates it, calls the operation and then either redirects with a flash message
 * (post/redirect/get) or shows the form again with the problems and everything the user typed.
 */
public final class FormPage {
    private static final int UNPROCESSABLE = 422;

    private final String view;
    private final String screen;
    private final FormDefinition definition;
    private final String action;
    private final ReferenceChoices choices;
    private final Optional<Validator> validator;
    private Optional<ScreenLink> up = Optional.empty();
    private FormValues values = FormValues.empty();

    FormPage(
            String view,
            String screen,
            FormDefinition definition,
            String action,
            ReferenceChoices choices,
            Optional<Validator> validator
    ) {
        this.view = view;
        this.screen = screen;
        this.definition = definition;
        this.action = action;
        this.choices = choices;
        this.validator = validator;
    }

    /**
     * Sets where the user goes back to.
     *
     * @param link the link
     * @return this page
     */
    public FormPage up(ScreenLink link) {
        this.up = Optional.of(link);
        return this;
    }

    /**
     * Sets the values the form starts with, such as the current values of the aggregate that is updated.
     *
     * @param prefilled the values
     * @return this page
     */
    public FormPage prefilled(FormValues prefilled) {
        this.values = prefilled;
        return this;
    }

    /**
     * Shows the form.
     *
     * @param model the model of the screen
     * @return the view name
     */
    public String open(Model model) {
        return show(model, values, Map.of(), List.of(), Optional.empty());
    }

    /**
     * Handles a submitted form.
     *
     * @param exchange  the request and response of the submission
     * @param operation the operation to run with the bound request record; it answers where to go next
     * @param <T>       the request record
     * @return the view name: a redirect when the operation ran, the form when it did not
     */
    @SuppressWarnings("unchecked")
    public <T> String submit(FormExchange exchange, Function<T, FormOutcome> operation) {
        var raw = FormValues.of(exchange.request());
        var binding = FormBinder.bind(definition.request(), raw);
        var submitted = binding.values();
        var add = raw.addRequested();
        if (add.isPresent()) {
            return show(exchange.model(), submitted, Map.of(), List.of(), add);
        }
        var errors = new LinkedHashMap<String, List<String>>();
        binding.errors().forEach((path, messages) -> errors.put(path, new ArrayList<>(messages)));
        if (binding.value() != null) {
            validate(binding.value()).forEach((path, messages) ->
                    errors.computeIfAbsent(path, ignored -> new ArrayList<>(messages)));
        }
        definition.uploads().forEach((field, rule) -> rule.violation(raw.file(field)).ifPresent(message ->
                errors.computeIfAbsent(field, ignored -> new ArrayList<>()).add(message)));
        if (!errors.isEmpty()) {
            return rejected(exchange, submitted, errors, List.of(), UNPROCESSABLE);
        }
        try {
            return accepted(exchange, operation.apply((T) binding.value()));
        } catch (ConstraintViolationException e) {
            return rejected(exchange, submitted, FormErrors.of(e.getConstraintViolations()), List.of(), UNPROCESSABLE);
        } catch (BadRequestException e) {
            return rejected(exchange, submitted, Map.of(), List.of(messageOf(e)), UNPROCESSABLE);
        } catch (ConflictException e) {
            return rejected(exchange, submitted, Map.of(), List.of(messageOf(e)), 409);
        }
    }

    private Map<String, List<String>> validate(Object request) {
        return validator.map(v -> FormErrors.of(v.validate(request))).orElse(Map.of());
    }

    private static String messageOf(RuntimeException e) {
        return e.getMessage() == null || e.getMessage().isBlank() ? FormMessages.SUBMISSION : e.getMessage();
    }

    private String accepted(FormExchange exchange, FormOutcome outcome) {
        return Screens.redirect(exchange.redirect(), outcome.path(), outcome.message());
    }

    private String rejected(
            FormExchange exchange,
            FormValues submitted,
            Map<String, List<String>> errors,
            List<String> formErrors,
            int status
    ) {
        exchange.response().setStatus(status);
        return show(exchange.model(), submitted, errors, formErrors, Optional.empty());
    }

    private String show(
            Model model,
            FormValues shown,
            Map<String, List<String>> errors,
            List<String> formErrors,
            Optional<String> growing
    ) {
        var fields = new FormBuilder(definition, shown, errors, choices, growing, screen).fields();
        var unplaced = new ArrayList<>(formErrors);
        var placed = new LinkedHashSet<String>();
        fields.forEach(field -> paths(field, placed));
        errors.forEach((path, messages) -> {
            if (!placed.contains(path)) {
                messages.forEach(message -> unplaced.add(path.isEmpty() ? message : "%s: %s"
                        .formatted(Screens.humanize(path), message)));
            }
        });
        model.addAttribute("screen",
                new FormScreen(definition.title(), action, definition.submit(), fields, unplaced, up));
        model.addAttribute("prefabScreenType", screen);
        model.addAttribute("prefabScreenKind", "form");
        return view;
    }

    private static void paths(FormField field, Set<String> out) {
        out.add(field.path());
        field.children().forEach(child -> paths(child, out));
    }
}
