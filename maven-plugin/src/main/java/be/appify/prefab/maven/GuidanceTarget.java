package be.appify.prefab.maven;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A coding agent whose instruction mechanism receives a pointer to, or a copy of, the Prefab guidance.
 *
 * <p>Every target adds only files that Prefab owns, except {@link #AGENTS}, which maintains one marked block inside
 * the project's own {@code AGENTS.md}.
 */
public enum GuidanceTarget {
    /** Claude Code: {@code .claude/rules/prefab.md} is loaded automatically at session start. */
    CLAUDE,
    /** The {@code AGENTS.md} convention read by Codex, Copilot, Cursor and many other agents. */
    AGENTS,
    /** GitHub Copilot path-specific instructions: {@code .github/instructions/prefab.instructions.md}. */
    COPILOT,
    /** Cursor project rules: {@code .cursor/rules/prefab.mdc}. */
    CURSOR;

    /** The targets used when none are requested. */
    public static final Set<GuidanceTarget> DEFAULTS = Set.copyOf(EnumSet.of(CLAUDE, AGENTS));

    /**
     * Parses a comma-separated list such as {@code claude,agents}.
     *
     * @param names target names, case-insensitive; blank means {@link #DEFAULTS}
     * @return the requested targets
     * @throws IllegalArgumentException when a name is unknown
     */
    public static Set<GuidanceTarget> parse(String names) {
        if (names == null || names.isBlank()) {
            return DEFAULTS;
        }
        var targets = EnumSet.noneOf(GuidanceTarget.class);
        for (var name : names.split(",")) {
            var normalized = name.strip().toUpperCase(Locale.ROOT);
            try {
                targets.add(valueOf(normalized));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Unknown agent target '" + name.strip() + "'; choose from "
                        + Arrays.stream(values()).map(target -> target.name().toLowerCase(Locale.ROOT))
                        .collect(Collectors.joining(", ")), e);
            }
        }
        return targets;
    }
}
