# Leave code generation: own the generated classes

**Budget:** 750 tokens. **Verified example:** [EjectorTest](../../../maven-plugin/src/test/java/be/appify/prefab/maven/eject/EjectorTest.java), which ejects a project and checks the result, a second run and a dry run.

Use this only when the project must stop generating code. It is one-way: afterwards nothing regenerates, so a change to an aggregate no longer changes the controller, service, repository, requests, responses or migration.

```bash
mvn prefab:eject -Dprefab.eject.dryRun=true
```

```bash
mvn prefab:eject
```

**Rules**
- Commit first, so that `git` is the undo. Run the dry run, read its list, then run the goal, then `mvn clean verify`.
- The goal moves `target/generated-sources` into `src/main/java`, the generated test sources into `src/test/java`, and the generated migrations plus the AsyncAPI document into `src/main/resources`.
- It removes annotations only the processor reads (`@Create`, `@GetById`, `@Filter`, ...) and the `prefab-annotation-processor` dependency. `@Aggregate`, `@Event` and other annotations the runtime reads stay.
- A file that already exists in `src` with other content is kept and reported; nothing is overwritten. A second run changes nothing.
- Keep the Prefab runtime dependencies: the ejected code calls them. A processor declared in a parent pom is only reported; remove it there.
- Run it per module. A module with `pom` packaging is skipped.

**Test:** `mvn clean verify` passes with no processor in the build, and `git status` lists the new sources.

**Common mistake:** copying files out of `target` and deleting the dependency by hand: the generated test sources, migrations and annotations are then left behind.

Details: [Ejecting from code generation](../generated-artefacts.md#619-ejecting-from-code-generation).
