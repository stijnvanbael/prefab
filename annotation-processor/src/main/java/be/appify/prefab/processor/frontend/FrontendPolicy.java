package be.appify.prefab.processor.frontend;

import be.appify.prefab.core.api.PrefabApi;
import java.util.Locale;
import java.util.Optional;

/** What a frontend exposes when neither the operation nor the aggregate selects frontends. */
@PrefabApi
public enum FrontendPolicy {
    /** Every public operation: REST, GraphQL and Thymeleaf. */
    ALL_PUBLIC("all"),
    /** Only the operations that select the frontend: MCP, where every tool is a deliberate choice. */
    EXPLICIT("explicit");

    private final String optionValue;

    FrontendPolicy(String optionValue) {
        this.optionValue = optionValue;
    }

    /**
     * The value of the {@code -Aprefab.frontend.<id>.default} compiler option that selects this policy.
     *
     * @return {@code all} or {@code explicit}
     */
    public String optionValue() {
        return optionValue;
    }

    /**
     * Parses the value of the {@code -Aprefab.frontend.<id>.default} compiler option.
     *
     * @param value the option value; case-insensitive
     * @return the policy, or empty when the value is neither {@code all} nor {@code explicit}
     */
    public static Optional<FrontendPolicy> parse(String value) {
        var normalized = value.trim().toLowerCase(Locale.ROOT);
        return java.util.Arrays.stream(values()).filter(policy -> policy.optionValue.equals(normalized)).findFirst();
    }
}
