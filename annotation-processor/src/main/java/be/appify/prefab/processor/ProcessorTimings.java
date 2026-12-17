package be.appify.prefab.processor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Records where the annotation processor spends its time, so that a slow build can be attributed to Prefab or to
 * something else, and a regression shows up as a number.
 *
 * <p>Timing is off unless {@value #OPTION} is {@code true}. The disabled instance runs every action directly, takes
 * no clock reading and allocates nothing, so a build that does not ask for the report does not pay for it.
 *
 * <p>Three dimensions are recorded, none of them needing the callers to know which is active:
 * <ul>
 *   <li><b>phases</b> of a round (validation, manifests, writers, file output, ...). They nest, and a phase reports
 *   its own time without that of the phases inside it, so the phases of a round add up to the round.</li>
 *   <li><b>plugins</b>, per hook, over the whole compilation. Plugin time lies inside a phase and is not subtracted
 *   from it.</li>
 *   <li><b>aggregates</b>, over the whole compilation: manifest building, writers and frontends of each one.</li>
 * </ul>
 */
interface ProcessorTimings {
    /** The processor option that turns the report on. */
    String OPTION = "prefab.timings.enabled";

    /** Timings that record nothing. */
    ProcessorTimings OFF = new ProcessorTimings() {
        @Override
        public <T> T phase(String name, Supplier<T> action) {
            return action.get();
        }

        @Override
        public void round(Runnable action) {
            action.run();
        }

        @Override
        public void plugin(Class<?> plugin, String hook, Runnable action) {
            action.run();
        }

        @Override
        public <T> T aggregate(String name, Supplier<T> action) {
            return action.get();
        }

        @Override
        public Optional<String> report() {
            return Optional.empty();
        }
    };

    /**
     * Creates the timings an option map asks for.
     *
     * @param options the processor options
     * @return a recording instance when {@value #OPTION} is {@code true}, otherwise {@link #OFF}
     */
    static ProcessorTimings of(Map<String, String> options) {
        return Boolean.parseBoolean(options.get(OPTION)) ? new Recording(System::nanoTime) : OFF;
    }

    /**
     * Times one processing round; phases timed inside it belong to it.
     *
     * @param action the round
     */
    void round(Runnable action);

    /**
     * Times a phase of the current round.
     *
     * @param name   the phase
     * @param action the work
     * @param <T>    the result type
     * @return the result of the action
     */
    <T> T phase(String name, Supplier<T> action);

    /**
     * Times a phase of the current round.
     *
     * @param name   the phase
     * @param action the work
     */
    default void phase(String name, Runnable action) {
        phase(name, () -> {
            action.run();
            return null;
        });
    }

    /**
     * Times one hook of a plugin.
     *
     * @param plugin the plugin class
     * @param hook   the name of the hook
     * @param action the work
     */
    void plugin(Class<?> plugin, String hook, Runnable action);

    /**
     * Charges the time of an action to an aggregate.
     *
     * @param name   the aggregate's name
     * @param action the work
     * @param <T>    the result type
     * @return the result of the action
     */
    <T> T aggregate(String name, Supplier<T> action);

    /**
     * Charges the time of an action to an aggregate.
     *
     * @param name   the aggregate's name
     * @param action the work
     */
    default void aggregate(String name, Runnable action) {
        aggregate(name, () -> {
            action.run();
            return null;
        });
    }

    /**
     * Describes everything recorded so far.
     *
     * @return the report, empty when timing is off
     */
    Optional<String> report();

    /** Clock of a recording instance, in nanoseconds; replaceable so that tests do not depend on the machine. */
    @FunctionalInterface
    interface Clock {
        long nanos();
    }

    /** The recording implementation. */
    final class Recording implements ProcessorTimings {
        /** Number of slowest aggregates and plugins the report lists. */
        private static final int REPORTED = 10;

        /** Hooks that took less than the 0.05 ms the report rounds away are left out of a plugin's breakdown. */
        private static final long MEASURABLE = 50_000;

        private final Clock clock;
        private final List<Map<String, Long>> rounds = new ArrayList<>();
        private final List<Long> roundTotals = new ArrayList<>();
        private final Map<String, Map<String, Long>> plugins = new LinkedHashMap<>();
        private final Map<String, Long> aggregates = new LinkedHashMap<>();
        private final Deque<long[]> openPhases = new ArrayDeque<>();
        private Map<String, Long> currentRound = new LinkedHashMap<>();

        Recording(Clock clock) {
            this.clock = clock;
        }

        @Override
        public void round(Runnable action) {
            currentRound = new LinkedHashMap<>();
            var start = clock.nanos();
            try {
                action.run();
            } finally {
                rounds.add(currentRound);
                roundTotals.add(clock.nanos() - start);
            }
        }

        @Override
        public <T> T phase(String name, Supplier<T> action) {
            // [start, time spent in nested phases]
            var frame = new long[] {clock.nanos(), 0};
            openPhases.push(frame);
            try {
                return action.get();
            } finally {
                openPhases.pop();
                var elapsed = clock.nanos() - frame[0];
                currentRound.merge(name, elapsed - frame[1], Long::sum);
                if (!openPhases.isEmpty()) {
                    openPhases.peek()[1] += elapsed;
                }
            }
        }

        @Override
        public void plugin(Class<?> plugin, String hook, Runnable action) {
            var start = clock.nanos();
            try {
                action.run();
            } finally {
                plugins.computeIfAbsent(plugin.getSimpleName(), ignored -> new LinkedHashMap<>())
                        .merge(hook, clock.nanos() - start, Long::sum);
            }
        }

        @Override
        public <T> T aggregate(String name, Supplier<T> action) {
            var start = clock.nanos();
            try {
                return action.get();
            } finally {
                aggregates.merge(name, clock.nanos() - start, Long::sum);
            }
        }

        @Override
        public Optional<String> report() {
            var report = new StringBuilder();
            var total = roundTotals.stream().mapToLong(Long::longValue).sum();
            report.append("Prefab timings: %s in %d round%s (annotation processing only, javac itself excluded)"
                    .formatted(millis(total), rounds.size(), rounds.size() == 1 ? "" : "s"));
            for (var i = 0; i < rounds.size(); i++) {
                report.append("\n  round %d: %s".formatted(i + 1, millis(roundTotals.get(i))));
                var phases = rounds.get(i);
                phases.entrySet().stream()
                        .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                        .forEach(phase -> report.append("\n    %-26s %s".formatted(phase.getKey(), millis(phase.getValue()))));
            }
            appendPlugins(report);
            appendAggregates(report);
            return Optional.of(report.toString());
        }

        private void appendPlugins(StringBuilder report) {
            if (plugins.isEmpty()) {
                return;
            }
            report.append("\n  plugins (inside the phases above), slowest first:");
            plugins.entrySet().stream()
                    .sorted(Comparator.comparingLong((Map.Entry<String, Map<String, Long>> entry) -> sum(entry.getValue()))
                            .reversed())
                    .limit(REPORTED)
                    .forEach(plugin -> report.append("\n    %-26s %s (%s)".formatted(plugin.getKey(),
                            millis(sum(plugin.getValue())), hooks(plugin.getValue()))));
        }

        private void appendAggregates(StringBuilder report) {
            if (aggregates.isEmpty()) {
                return;
            }
            report.append("\n  slowest aggregates (manifest, writers and frontends):");
            aggregates.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .limit(REPORTED)
                    .forEach(aggregate -> report.append("\n    %-26s %s".formatted(aggregate.getKey(),
                            millis(aggregate.getValue()))));
        }

        private static String hooks(Map<String, Long> hooks) {
            return hooks.entrySet().stream()
                    .filter(hook -> hook.getValue() >= MEASURABLE)
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .map(hook -> hook.getKey() + " " + millis(hook.getValue()))
                    .reduce((left, right) -> left + ", " + right)
                    .orElse("");
        }

        private static long sum(Map<String, Long> values) {
            return values.values().stream().mapToLong(Long::longValue).sum();
        }

        private static String millis(long nanos) {
            return String.format(Locale.ROOT, "%.1f ms", nanos / 1_000_000.0);
        }
    }
}
