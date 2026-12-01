# Project Architecture and Structure

jlint is organized into multiple Gradle modules so that the contract rules are written against, the linter itself,
the rule sets and the two front ends (the command line and the Gradle plugin) stay separate. A rule set never sees
how the linter is configured or run, and a front end never needs to know which rules exist.

## Modules

The project is split into several modules, each serving a specific purpose. Dependencies only point "down": the API
depends on nothing, and everything else builds on it.

### Base (the contract and the linter)

- **`jlint-api`**: The heart of jlint. It holds the contract every rule and tool is written against: `Rule`,
  `FileCheck`, `RuleContext`, findings, fixes and text edits, rule metadata, comments and `Prose`. It depends on the
  JDK only, so a third-party rule set needs nothing else.
- **`jlint-config`**: Loads, validates and merges `jlint.yml` (presets, `extends`, per-path overrides and rule
  options) with SnakeYAML Engine, reports problems at their position in the file, and generates the JSON Schema
  that editors use for completion.
- **`jlint-doc`**: Parses classic Javadoc and Markdown `///` documentation comments, extracts their prose with a map
  back to source offsets, and converts between the two styles.
- **`jlint-engine`**: Parses sources with javac and runs the configured rules. It owns the single tree walk,
  suppressions, baselines, the incremental cache and the fixer.
- **`jlint-report`**: The reporters: console, JSON, SARIF 2.1.0 and GitHub Actions annotations.

### Rule sets

Each rule set is an ordinary jar that registers a `RuleProvider` in
`META-INF/services/io.github.stringdotjar.jlint.api.RuleProvider` and may ship preset fragments as
`jlint/presets/<name>.yml`. Third-party rule sets plug in exactly the same way.

- **`jlint-rules`**: The built-in rule set: code, structure, naming, documentation and performance rules.
- **`jlint-grammar`**: Lightweight spelling and grammar rules for comments, with no large dependencies
  ([details](jlint-grammar/README.md)).
- **`jlint-languagetool`**: An optional grammar rule backed by LanguageTool. It is large, so it is only loaded when
  `grammar.languagetool.enabled` is set ([details](jlint-languagetool/README.md)).

### Front ends

- **`jlint-cli`**: The `jlint` command (`check`, `fix`, `baseline`, `explain`, `rules`, `init`, `schema`). Besides
  the plain jar for Maven Central, it builds a single runnable jar with every rule set inside and the release zip
  with the `bin/jlint` wrappers.
- **`jlint-gradle`**: The `io.github.stringdotjar.jlint` Gradle plugin. It adds the `jlint { }` extension and, for
  every source set, a lint task, a fix task and a baseline task, plus the aggregates `jlintCheck`, `jlintFix` and
  `jlintBaseline`.
- **`jlint-gradle-worker`**: The entry point that runs the linter inside the plugin's forked worker process.

### Misc.

- **`jlint-docs`**: Generates the reference documentation in [`docs/`](docs) (rule pages, presets, the
  configuration reference and the JSON Schema) from the rule metadata.

## How a run works

Think of a run as a factory line with one inspection pass per file.

1. **Configuration.** `ConfigLoader` reads `jlint.yml`, merges the presets it extends (including every preset
   fragment the rule sets ship), and asks each rule to check its options with `Rule.validate(...)`. Problems are
   reported at the line and column of the option.
2. **Parsing.** The `Linter` groups files into batches and parses each batch with one javac task. Typed rules need
   attribution, which is expensive, so it only happens when typed analysis is requested and some typed rule is on.
3. **Checking.** For every file, each enabled rule's `start(RuleContext)` returns a per-file `FileCheck`. The engine
   walks the syntax tree **once** and calls `enter` and `leave` for the `Tree.Kind`s each check asked for. Rules are
   stateless factories, so the same rule instance can serve several files at once.
4. **Reporting.** Rules call `RuleContext.report(...)` and never choose their own level; the engine applies the
   configured one. A crash in one rule becomes a `jlint/rule-crash` finding and never stops the other rules.
5. **Filtering.** Suppression comments and `@SuppressWarnings("jlint:...")` remove findings, then the optional
   baseline removes the findings that were already known.
6. **Output.** The reporters print or write the result. `jlint fix` and the fix tasks instead apply the safe fixes
   the findings offer, and repeat until nothing is left to fix.

The incremental cache stores the findings of each file under a hash of its content, the configuration and the rule
set, so an unchanged file is not checked again.

## The Gradle plugin and its worker

The Gradle daemon may run an older JDK than the Java 25 the linter needs. That is why the plugin is split in two:

- `jlint-gradle` compiles for **Java 17** and never loads a linter class. It only configures tasks.
- Every task forks a worker process on a **Java 25** toolchain. The plugin resolves `jlint-gradle-worker`, the
  engine and the rule sets from the project's repositories, at the plugin's `toolVersion`, and puts them on the
  worker's class path. The worker finds `LintRunner` through the service loader and writes the finding counts back
  to a small result file.

## Generated documentation

Everything in [`docs/`](docs) is generated by `./gradlew generateDocs` from the rule metadata and the templates in
`jlint-docs`. The build fails while `docs/` is out of date, so the reference always matches the code. The
[handbook](handbook/README.md) is written by hand.

## Build System

jlint uses **Gradle** with the **Kotlin DSL** as its build system.

### Key Files and Folders

- **`build.gradle.kts`**: The root project. It aggregates the test coverage of every module, enforces the coverage
  floor (70% of lines and 60% of branches), and registers `jlintSelf` and `jlintSelfFix`, which lint jlint's own
  sources with jlint.
- **`settings.gradle.kts`**: Registers every module and includes `build-logic`.
- **`build-logic/`**: The convention plugins every module applies: `jlint.java-conventions` (toolchain 25, compiler
  flags, JUnit, JaCoCo, strict Javadoc), `jlint.publishing` (Maven Central), and the combinations
  `jlint.java-library`, `jlint.application` and `jlint.gradle-plugin`.
- **`gradle/libs.versions.toml`**: The version catalog. Every library version lives here.
- **`gradle.properties`**: The version, the Maven publishing details and the Gradle settings.
- **`jlint.yml`**: The configuration `jlintSelf` uses for jlint's own sources.

### Dependency Management

Each module declares its dependencies in its own `build.gradle.kts`, using `api` for types it exposes to other
modules and `implementation` for everything else. Rule sets that a front end only needs at run time are added as
`runtimeOnly`.

## GitHub Integration

jlint's GitHub configuration lives in [`.github/`](.github). The `CI` workflow runs `./gradlew build` on every push
and pull request to `master`, and the `Release` workflow publishes a tagged version (see
[RELEASING.md](RELEASING.md)).
