# Annotation processor timings

Contributor documentation: where the annotation processor spends its time, how to measure it, and the baseline to
compare against. Application developers find the short version in
[Troubleshooting](troubleshooting.md#slow-compilation-where-does-the-time-go).

## The report

`-Aprefab.timings.enabled=true` makes `PrefabProcessor` print one `NOTE` at the end of the last round (see
`ProcessorTimings`). Without the option every timing call is a direct call of the action on a shared no-op instance: no
clock is read and nothing is allocated, so the option costs nothing measurable when it is off.

| Part | What it measures |
|------|------------------|
| Round | Wall time of one call of `process`, and the phases inside it |
| Phase | `setup`, `incremental state`, `validation`, `event files`, `manifests`, `aggregate writers`, `file output`, `views`, `additional files`, `frontends`, `global files`, `finish`. Nested phases report their own time only, so the phases of a round add up to the round. `file output` is the flush of the buffered generated files, taken out of `aggregate writers` |
| Plugin | Per plugin and hook (`initContext`, `writeAdditionalFiles`, `writeGlobalFiles`, `writeFrontend`, `finishProcessing`) over the whole compilation. A plugin's time lies inside a phase and is not subtracted from it |
| Aggregate | Manifest building, writers and frontend writers of one aggregate, over all rounds, slowest first (ten are listed) |

What is **not** in it: javac itself, including the compilation of everything Prefab generates. The first aggregate pays
for class loading and JIT warm-up (about 300 ms in the baseline below, against about 40 ms for the next ones): compare
aggregates of similar shape.

To add a phase, wrap the call in `timings.phase("name", ...)` in `PrefabProcessor`; to charge a plugin hook, give it a name
in `hook(...)`. A new phase needs no other change.

## The synthetic model

The module `processor-timings` compiles a generated model with the real processor and every plugin that Prefab ships
(REST and Thymeleaf frontends, Kafka, Postgres migrations, security, OpenAPI and AsyncAPI documentation, conformance
tests). `SyntheticModel` writes N aggregates: the even ones are roots with a full-text filter, an equality filter with
autocomplete, a price range, a reference to the previous root, a create, two updates, a delete, a `@ViewOf` overview and an
`@Event`; each odd one is a child (`@Parent`) of the root before it and is created by the root's event. At 200
aggregates that is 100 roots, 100 children, 100 views and 100 events, and the processor generates about 2,600 sources
(main and test support).

The ordinary build compiles 8 aggregates (about 4 s) so that the generator keeps working. The size is the property
`prefab.timings.aggregates`:

```bash
mvn -pl processor-timings -am test -Dtest=SyntheticModelTimingsTest -Dsurefire.failIfNoSpecifiedTests=false \
    -Dprefab.timings.aggregates=200
```

The report is printed and written to `processor-timings/target/processor-timings/report-<N>.txt`, with the number of
generated sources, the time of the whole compilation, the Java version and the number of processors.

The workflow `.github/workflows/processor-timings.yml` runs the 200-aggregate model every Monday and on demand
(`workflow_dispatch`, with the size as input). The report is in the job summary and in the artifact
`processor-timings-<run id>` (kept 90 days). Compare two runs on the **same runner type**: absolute numbers vary with the
machine, a change in the *share* of a phase, or in the growth between 100 and 200 aggregates, does not.

## Baseline

Measured on a 4-core cloud container, Java 21 (the processor targets 25; the JIT differs, the proportions do not), cold
JVM, one run. Times in milliseconds; the processor total excludes javac.

| Aggregates | Generated sources | Processor | Whole compilation (javac included) |
|-----------:|------------------:|----------:|-----------------------------------:|
| 8 | 104 | 1,618 | 3,889 |
| 100 | 1,300 | 5,984 | 15,361 |
| 200 | 2,600 | 9,421 | 23,998 |

The processor grows less than linearly (25 times the aggregates, 5.8 times the time: a fixed cost of about 1 s is paid once
and the JIT warms up), so there is no quadratic hot spot in the whole. javac needs more time for the generated code than
the processor needs to write it (about 14.5 s of 24 s at 200 aggregates). Phases of round 1 at 200 aggregates:

| Phase | ms | Share of the processor |
|-------|---:|-----------------------:|
| frontends | 3,178 | 34 % |
| additional files | 2,008 | 21 % |
| aggregate writers | 1,758 | 19 % |
| file output | 622 | 7 % |
| global files | 549 | 6 % |
| manifests | 248 | 3 % |
| views | 208 | 2 % |
| validation | 113 | 1 % |
| setup, incremental state | 40 | < 1 % |

Rounds 2 and 3 (the round that sees the generated sources, and the last one) take 338 ms and 292 ms. The slowest plugins at
200 aggregates: `RestFrontendPlugin` 1,558, `ThymeleafFrontendPlugin` 1,501, `AssertionPlugin` 409,
`ConformanceTestPlugin` 351, `UpdatePlugin` 298, `MotherPlugin` 254, `CreatePlugin` 226, `DbMigrationPlugin` 197,
`SecurityReportPlugin` 178, `SerializationPlugin` 172.

### What the baseline says

- **Code generation per aggregate is the cost.** Frontends, aggregate writers and the `writeAdditionalFiles` of the
  test-support plugins (assertions, conformance tests, mothers, create and update test clients) are 74 % of the processor
  and each grows with the number of aggregates. Nothing in the processor outside of generation takes more than 3 % of the
  time. TASK-559 looks at the frontend writers, the largest part.
- **Writing the files is 7 %** (622 ms for 2,600 files, about 0.24 ms each) and needs no task: the buffering of
  `GeneratedFiles` is already what keeps a failed aggregate from leaving half its sources.
- **Round 2 validation scales worse than the model**: 15 ms at 8, 93 ms at 100, 244 ms at 200 aggregates, because the round
  validates the sources the processor generated itself. It is small (2.6 % of the processor) but it is the one phase that is
  more than linear: TASK-558.
- **Database migrations are cheap** (197 ms, 2 %): no task.
- **The first aggregate costs 300 ms** (class loading and JIT warm-up) and is not a regression to chase.
- **The `finish` phase (162 ms) and the `incremental state` of the last round (127 ms)** are fixed per compilation and
  reconcile the inventory of generated test sources; at about 0.5 s of 9.4 s they are not worth a task until a model with more
  generated test sources shows them growing.

### Updating the baseline

Run the 200-aggregate model (and 100, to see the growth), paste the three rows and the phase table, and say which Java
version and machine produced them. When a task in the list above lands, replace the number it was filed for and the
sentence that explains it.
