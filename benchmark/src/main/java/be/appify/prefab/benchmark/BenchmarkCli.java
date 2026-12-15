package be.appify.prefab.benchmark;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Command-line entry point of the Prefab agent benchmark. Run it through {@code benchmark/run.sh}; see
 * {@code backlog/docs/benchmark.md} for the full guide.
 */
public final class BenchmarkCli {
    private static final DateTimeFormatter RUN_ID_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
            .withZone(ZoneOffset.UTC);
    private static final String USAGE = """
            Prefab agent benchmark

            Usage: benchmark/run.sh <command> [options]

            Commands:
              run        Run tasks with an agent and write a report
                           --model <id>           model to test, e.g. claude-haiku-5-5 (needs --model or --profile
                                                  for --agent claude)
                           --profile <name>       model profile from benchmark/models: model, endpoint, timeouts
                                                  (a local Qwen via Ollama, for example); --model overrides its model
                           --context <name>       documentation setup from benchmark/contexts (default: none)
                           --agent <name>         claude (default), reference or noop
                           --tasks <globs>        comma-separated task ids, categories or tiers (quick, feature,
                                                  brownfield), globs allowed (default: all)
                           --repeat <n>           attempts per task (default: 1)
                           --parallel <n>         attempts running at the same time (default: 2, or the profile's)
                           --triage-model <id>    let this model classify failures (default: heuristics only)
                           --results <dir>        report directory (default: benchmark/results/<run-id>)
                           --work-dir <dir>       workspace directory (default: <tmp>/prefab-benchmark/<run-id>)
                           --claude <path>        Claude Code CLI executable (default: claude)
                           --hide <paths>         extra comma-separated paths to hide from the agent (the
                                                  repository, the folder holding it and the work root always are)
                           --keep-workspaces      keep workspaces of passed attempts too
                           --resume <run-dir>     rerun the rate-limited and skipped attempts of an earlier run
              validate   Check every task: the reference solution must pass, the starting project must fail
                           --tasks, --parallel, --work-dir as above
              list       List tasks and contexts
              compare    Compare runs: compare <report.json>... [--output <file.md>]
              classify   Re-render a report after editing its classifications.yml: classify <run-dir>
            """;

    private BenchmarkCli() {
    }

    /**
     * Runs a command.
     *
     * @param args command and options
     */
    public static void main(String... args) {
        try {
            var arguments = CliArguments.parse(args);
            var paths = BenchmarkPaths.discover(Path.of(arguments.option("repository", ".")));
            int exitCode = switch (arguments.command()) {
                case "run" -> run(paths, arguments);
                case "validate" -> validate(paths, arguments);
                case "list" -> list(paths);
                case "compare" -> compare(arguments);
                case "classify" -> classify(arguments);
                default -> {
                    System.out.println(USAGE);
                    yield "help".equals(arguments.command()) ? 0 : 2;
                }
            };
            System.exit(exitCode);
        } catch (IllegalArgumentException e) {
            System.err.println("error: " + e.getMessage());
            System.exit(2);
        }
    }

    private static int run(BenchmarkPaths paths, CliArguments arguments) {
        if (arguments.option("resume").isPresent()) {
            return resume(paths, arguments, Path.of(arguments.option("resume").orElseThrow()));
        }
        var agentName = arguments.option("agent", "claude");
        var claude = arguments.option("claude", "claude");
        var startedAt = Instant.now();
        var context = ContextSetup.load(paths.contexts(), arguments.option("context", "none"));
        var profile = agentName.equals("claude") ? profile(paths, arguments, null) : null;
        var model = profile != null ? profile.name() : arguments.option("model").orElse(agentName);
        var runId = RUN_ID_TIME.format(startedAt) + "-" + sanitize(model) + "-" + context.name();
        var workDirectory = workDirectory(arguments, runId);
        var isolation = isolation(paths, arguments, workDirectory);
        var agent = switch (agentName) {
            case "claude" -> new ClaudeCodeAgent(profile, claude,
                    ClaudeCodeAgent.forbiddenMarkers(paths.repository()), isolation);
            case "reference" -> new ReferenceAgent(ProjectVersions.read(paths.repository()));
            case "noop" -> new NoopAgent();
            default -> throw new IllegalArgumentException("Unknown agent " + agentName);
        };
        var tasks = new TaskCatalog(paths.tasks()).select(arguments.listOption("tasks"));
        var triage = arguments.option("triage-model").map(triageModel -> new Triage(triageModel, claude)).orElse(null);
        if (agent instanceof ClaudeCodeAgent) {
            describe(isolation);
        }
        var resultsDirectory = Path.of(arguments.option("results", paths.results().resolve(runId).toString()));
        var parallel = arguments.intOption("parallel", profile != null ? profile.parallel() : 2);
        var options = new BenchmarkRunner.Options(arguments.intOption("repeat", 1), parallel, triage,
                arguments.flag("keep-workspaces"));
        var report = runner(paths, options).run(tasks, agent, context,
                runInfo(paths, runId, startedAt, resultsDirectory, workDirectory));
        writeReport(report, resultsDirectory);
        System.out.printf("%nPass rate %d/%d = %s%nReport: %s%n", report.passedCount(), report.results().size(),
                report.passRate().format(), resultsDirectory.resolve("report.md"));
        var limited = report.results().stream().anyMatch(result -> result.agent().status() == Agent.Status.RATE_LIMITED);
        if (limited) {
            System.out.println("The run stopped early because the model API reported a usage or rate limit.");
        }
        return limited ? 3 : 0;
    }

    /**
     * Resolves the model to drive: a named profile (whose model {@code --model} may override), or a plain model id.
     * A resumed run passes the model of the run it continues; a profile with endpoint settings must be named again.
     */
    private static ModelProfile profile(BenchmarkPaths paths, CliArguments arguments, String fallbackModel) {
        var model = arguments.option("model");
        return arguments.option("profile")
                .map(name -> ModelProfile.load(paths.models(), name))
                .map(profile -> model.map(profile::withModel).orElse(profile))
                .orElseGet(() -> ModelProfile.hosted(model.or(() -> Optional.ofNullable(fallbackModel))
                        .orElseThrow(() -> new IllegalArgumentException("--model or --profile is required"))));
    }

    /**
     * Continues a run that a usage or rate limit stopped: reruns its rate-limited and skipped attempts with the same
     * model and context, and merges them into the existing report.
     */
    private static int resume(BenchmarkPaths paths, CliArguments arguments, Path resultsDirectory) {
        var previous = RunReport.read(resultsDirectory.resolve("report.json"));
        var catalog = new TaskCatalog(paths.tasks());
        var tasks = catalog.all().stream().collect(java.util.stream.Collectors.toMap(BenchmarkTask::id, task -> task));
        var redo = previous.results().stream()
                .filter(result -> result.agent().status() == Agent.Status.RATE_LIMITED
                        || result.agent().status() == Agent.Status.SKIPPED)
                .map(result -> new BenchmarkRunner.Attempt(tasks.get(result.taskId()), result.attempt()))
                .toList();
        if (redo.isEmpty()) {
            System.out.println("Nothing to resume: no rate-limited or skipped attempts in " + resultsDirectory);
            return 0;
        }
        var context = ContextSetup.load(paths.contexts(), previous.context());
        var workDirectory = workDirectory(arguments, previous.runId());
        var profile = profile(paths, arguments, previous.model());
        var agent = new ClaudeCodeAgent(profile, arguments.option("claude", "claude"),
                ClaudeCodeAgent.forbiddenMarkers(paths.repository()), isolation(paths, arguments, workDirectory));
        var options = new BenchmarkRunner.Options(previous.repeat(), arguments.intOption("parallel", profile.parallel()),
                null, arguments.flag("keep-workspaces"));
        System.out.printf("Resuming %d attempts of %s%n", redo.size(), previous.runId());
        var rerun = runner(paths, options).runAttempts(redo, agent, context, new BenchmarkRunner.RunInfo(previous.runId(),
                previous.startedAt(), resultsDirectory, workDirectory, previous.prefabVersion(), previous.gitCommit()));
        var replaced = rerun.results().stream().map(TaskResult::key).collect(java.util.stream.Collectors.toSet());
        var merged = new ArrayList<>(previous.results().stream()
                .filter(result -> !replaced.contains(result.key())).toList());
        merged.addAll(rerun.results());
        merged.sort(java.util.Comparator.comparing(TaskResult::taskId).thenComparing(TaskResult::attempt));
        var report = previous.withResults(merged);
        writeReport(report, resultsDirectory);
        System.out.printf("%nPass rate %d/%d = %s%nReport: %s%n", report.passedCount(), report.results().size(),
                report.passRate().format(), resultsDirectory.resolve("report.md"));
        var limited = report.results().stream().anyMatch(result -> result.agent().status() == Agent.Status.RATE_LIMITED
                || result.agent().status() == Agent.Status.SKIPPED);
        return limited ? 3 : 0;
    }

    private static int validate(BenchmarkPaths paths, CliArguments arguments) {
        var tasks = new TaskCatalog(paths.tasks()).select(arguments.listOption("tasks"));
        var context = ContextSetup.load(paths.contexts(), "none");
        var options = new BenchmarkRunner.Options(1, arguments.intOption("parallel", 2), null, false);
        var startedAt = Instant.now();
        var problems = new ArrayList<String>();
        for (Agent agent : List.of(new ReferenceAgent(ProjectVersions.read(paths.repository())), new NoopAgent())) {
            var runId = "validate-" + RUN_ID_TIME.format(startedAt) + "-" + agent.name();
            var work = workDirectory(arguments, runId);
            var report = runner(paths, options).run(tasks, agent, context,
                    runInfo(paths, runId, startedAt, work.resolve("results"), work.resolve("workspaces")));
            writeReport(report, work.resolve("results"));
            var expectPass = agent instanceof ReferenceAgent;
            report.results().stream()
                    .filter(result -> result.passed() != expectPass)
                    .forEach(result -> problems.add("%s: %s %s (%s)".formatted(result.taskId(), agent.name(),
                            expectPass ? "fails" : "passes", result.logs())));
        }
        if (problems.isEmpty()) {
            System.out.printf("%nAll %d tasks are valid: references pass, starting projects fail.%n", tasks.size());
            return 0;
        }
        System.out.printf("%n%d problems:%n", problems.size());
        problems.forEach(problem -> System.out.println("  " + problem));
        return 1;
    }

    private static int list(BenchmarkPaths paths) {
        var tasks = new TaskCatalog(paths.tasks()).all();
        System.out.printf("%d tasks:%n", tasks.size());
        tasks.forEach(task -> System.out.printf("  %-40s %-11s %-18s %s%n", task.id(), task.tier().id(),
                task.category(), task.title()));
        System.out.println("\nTiers:");
        Arrays.stream(Tier.values()).forEach(tier -> System.out.printf("  %-20s %d tasks%n", tier.id(),
                tasks.stream().filter(task -> task.tier() == tier).count()));
        System.out.println("\nModel profiles:");
        ModelProfile.available(paths.models()).forEach(name -> System.out.printf("  %-20s %s%n", name,
                ModelProfile.load(paths.models(), name).description()));
        System.out.println("\nContexts:");
        ContextSetup.available(paths.contexts()).forEach(name -> System.out.printf("  %-20s %s%n", name,
                ContextSetup.load(paths.contexts(), name).description()));
        return 0;
    }

    private static int compare(CliArguments arguments) {
        if (arguments.positional().isEmpty()) {
            throw new IllegalArgumentException("compare needs one or more report.json files");
        }
        var reports = arguments.positional().stream().map(Path::of).map(RunReport::read).toList();
        var markdown = MarkdownReport.compare(reports);
        arguments.option("output").ifPresentOrElse(
                output -> FileTrees.writeString(Path.of(output), markdown),
                () -> System.out.println(markdown));
        return 0;
    }

    private static int classify(CliArguments arguments) {
        if (arguments.positional().size() != 1) {
            throw new IllegalArgumentException("classify needs a run directory");
        }
        var directory = Path.of(arguments.positional().getFirst());
        var paths = BenchmarkPaths.discover(Path.of(arguments.option("repository", ".")));
        writeReport(refreshAgentMetrics(RunReport.read(directory.resolve("report.json")), paths), directory);
        System.out.println("Updated " + directory.resolve("report.md"));
        return 0;
    }

    /**
     * Recomputes tokens, turns, builds, cost and the time to the first green build from the kept transcripts, so
     * parser fixes apply to old runs.
     */
    private static RunReport refreshAgentMetrics(RunReport report, BenchmarkPaths paths) {
        var markers = ClaudeCodeAgent.forbiddenMarkers(paths.repository());
        return report.withResults(report.results().stream().map(result -> {
            var transcript = Path.of(result.logs()).resolve("transcript.jsonl");
            if (!java.nio.file.Files.isRegularFile(transcript)) {
                return result;
            }
            var parsed = TranscriptParser.parse(transcript, markers);
            var agent = result.agent();
            var refreshed = new Agent.AgentOutcome(agent.status(), parsed.usage(), parsed.turns(),
                    parsed.buildAttempts(), parsed.costUsd(), agent.duration(), agent.contaminated(),
                    parsed.complete() ? parsed.finalMessage() : agent.message(),
                    parsed.firstGreenBuild().or(agent::firstGreenBuild));
            return new TaskResult(result.taskId(), result.category(), result.tier(), result.attempt(),
                    result.passed(), refreshed, result.acceptance(), result.acceptanceDuration(), result.failure(),
                    result.logs());
        }).toList());
    }

    private static void writeReport(RunReport report, Path directory) {
        var classified = ClassificationOverrides.apply(report, directory);
        classified.write(directory.resolve("report.json"));
        FileTrees.writeString(directory.resolve("report.md"), MarkdownReport.render(classified));
    }

    private static BenchmarkRunner runner(BenchmarkPaths paths, BenchmarkRunner.Options options) {
        return new BenchmarkRunner(paths, ProjectVersions.read(paths.repository()), options);
    }

    private static BenchmarkRunner.RunInfo runInfo(BenchmarkPaths paths, String runId, Instant startedAt,
            Path resultsDirectory, Path workDirectory) {
        var versions = ProjectVersions.read(paths.repository());
        var commit = new Git(paths.repository(), workDirectory.resolve("repository-git.log")).describeHead();
        return new BenchmarkRunner.RunInfo(runId, startedAt, resultsDirectory, workDirectory, versions.prefab(), commit);
    }

    /**
     * Hides the repository, the folder that holds it (sibling checkouts and other Prefab applications), the parent of
     * this run's work directory (other runs' workspaces) and any {@code --hide} paths. The default work directory lives
     * in its own {@code <tmp>/prefab-benchmark} folder for this reason.
     */
    private static Isolation isolation(BenchmarkPaths paths, CliArguments arguments, Path workDirectory) {
        var hidden = new ArrayList<Path>(List.of(paths.repository()));
        sourceFolder(paths.repository()).ifPresent(hidden::add);
        hidden.add(workDirectory.toAbsolutePath().getParent());
        arguments.listOption("hide").stream().map(Path::of).forEach(hidden::add);
        return Isolation.hiding(hidden);
    }

    /**
     * The folder that holds the checkout, unless that is the home directory or the file system root: hiding those
     * would hide the JDK, {@code ~/.m2} and Claude Code's own configuration as well.
     */
    static Optional<Path> sourceFolder(Path repository) {
        var parent = repository.toAbsolutePath().normalize().getParent();
        var home = Path.of(System.getProperty("user.home")).toAbsolutePath().normalize();
        return Optional.ofNullable(parent)
                .filter(folder -> folder.getParent() != null && !home.startsWith(folder));
    }

    private static void describe(Isolation isolation) {
        switch (isolation) {
            case Isolation.MountNamespace namespace ->
                    System.out.println("Hiding from the agent (mount namespace): " + namespace.hidden());
            case Isolation.ClaudeSandbox sandbox ->
                    System.out.println("Hiding from the agent (Claude Code sandbox): " + sandbox.hidden());
            case Isolation.None none -> System.out.println("warning: cannot hide the repository from the agent on this"
                    + " machine (needs macOS, or Linux with root and unshare); attempts that read benchmark sources are"
                    + " marked contaminated");
        }
    }

    private static Path workDirectory(CliArguments arguments, String runId) {
        return arguments.option("work-dir").map(Path::of)
                .orElse(Path.of(System.getProperty("java.io.tmpdir"), "prefab-benchmark"))
                .resolve(runId);
    }

    private static String sanitize(String text) {
        return text.replaceAll("[^A-Za-z0-9.-]+", "-");
    }
}
