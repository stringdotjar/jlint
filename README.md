# jlint

jlint is a linter for Java source code, configured with a single YAML file. It runs as a Gradle plugin or as a
standalone command-line tool, and checks style, structure, performance, documentation and the grammar of your
comments.

**Status: 1.0.0**, the first stable release.

## Why jlint

- **One readable YAML file.** A `jlint.yml` with presets, per-path overrides and a generated JSON Schema, so your
  editor completes rule ids and options and flags typos while you type.
- **Rules other linters lack.** Field ordering by memory layout (`field-layout`), allocations and iterators in hot
  paths (`hot-path-allocation`, `iterator-in-hot-path`), full support for `///` Markdown documentation comments next
  to classic Javadoc, and spelling and grammar checks for comments (`spelling`, `article-agreement`, an optional
  LanguageTool rule).
- **Real syntax trees.** Rules see the javac syntax tree through the public `com.sun.source` API, the raw source
  text, every comment and the extracted prose of documentation. Typed rules can also resolve symbols and types.
- **Safe automatic fixes.** `jlint fix` and `./gradlew jlintFix` apply the fixes that rules offer, with a
  `--dry-run` (`--preview` in Gradle) that prints a diff.
- **Fits into CI.** Console, JSON, SARIF 2.1.0 and GitHub Actions annotation output, an incremental cache, and
  baselines so a large code base can adopt jlint without fixing everything first.
- **Extensible.** Third-party rule sets plug in through a `ServiceLoader` interface, exactly like the built-in ones.

## Quick start with Gradle

Apply the plugin to a Java project:

```kotlin
// build.gradle.kts
plugins {
  java
  id("io.github.stringdotjar.jlint") version "1.0.0"
}
```

Until the plugin is available on the Gradle Plugin Portal, add Maven Central to the plugin repositories in
`settings.gradle.kts`:

```kotlin
// settings.gradle.kts
pluginManagement {
  repositories {
    mavenCentral()
    gradlePluginPortal()
  }
}
```

The plugin downloads the linter itself from the repositories of the project, so the project also needs
`mavenCentral()` in its `repositories { }` block.

Add a `jlint.yml` next to it (in the root project, or in the project itself):

```yaml
extends:
  - jlint:recommended

rules:
  naming: error
  field-layout: warn

overrides:
  - paths: ["src/test/**"]
    rules:
      missing-javadoc: off
```

Then run the checks:

```sh
./gradlew jlintCheck     # lint every source set; check depends on it too
./gradlew jlintFix       # apply the safe fixes (add --preview to print a diff instead)
```

The linter runs in a forked worker on the project's Java toolchain and needs Java 25 there; Gradle itself may run on
Java 17 or newer. The `jlint { }` block sets the configuration file, the linter version, typed analysis, the warning
limit, the baseline, the cache, the fix passes and the reports. Every setting has a default, so the block is optional:

```kotlin
jlint {
  configFile = layout.projectDirectory.file("jlint.yml") // default: jlint.yml of the root, then of the project
  toolVersion = "1.0.0"                                  // default: the version of the plugin
  typed = false                                          // true runs the typed rules with the compile class path
  ignoreFailures = false
  maxWarnings = 10                                       // more warnings than this fail the build
  baseline = layout.projectDirectory.file("jlint-baseline.yml") // default: jlint-baseline.yml next to jlint.yml
  useBaseline = true                                            // false reports every finding
  cacheDir = layout.buildDirectory.dir("jlint-cache")           // the incremental cache (this is the default)
  fixPasses = 10                                                // the most fix passes jlintFix makes
  reports {
    console { required = true }
    json { required = true }
    sarif { required = true }
    github { required = true }                           // on by default when GITHUB_ACTIONS=true
  }
}
```

Each lint task writes its JSON and SARIF reports to `build/reports/jlint/<task>.json` and `<task>.sarif`; set
`outputLocation` on a report to choose another directory. A single lint task can override these defaults in its own
`reports { }` block, where `outputLocation` is a file.

The plugin adds `jlint<SourceSet>`, `jlintFix<SourceSet>` and `jlintBaseline<SourceSet>` tasks for each source set,
plus `jlintCheck`, `jlintFix` and `jlintBaseline` for all of them. Third-party rule jars go into the `jlint`
configuration: `dependencies { jlint("com.example:rules:1.0") }`.

## Quick start with the command line

Download `jlint-1.0.0.zip` from the releases page, unpack it and put its `bin` directory on your `PATH`. It needs
Java 25 or newer. You can also run the single jar inside it directly with `java -jar jlint-cli-1.0.0-all.jar`.

```sh
jlint init                      # write a commented starter jlint.yml
jlint check                     # lint the current directory
jlint check --changed           # only the files git reports as changed
jlint check --report sarif=build/jlint.sarif   # console output plus a SARIF file
jlint baseline                  # record the current findings in jlint-baseline.yml
jlint fix --dry-run             # show the safe fixes as a diff
jlint explain field-layout      # what a rule checks, its options and examples
jlint rules                     # list every rule
jlint schema --output jlint.schema.json
```

The exit status is `0` when the run is clean (or has only warnings within `--max-warnings`), `1` when there are
errors, and `2` for bad usage, an invalid configuration or an I/O problem. Every command accepts `--config <file>`,
`--base-dir <dir>`, `--rules-path <jars>` and `--quiet`; run `jlint <command> --help` for every option of a command.

## Documentation

New to jlint? Start with the [handbook](handbook/README.md), a short, beginner-friendly guide from installing jlint
to writing your own rules.

- [Rule reference](docs/rules/README.md): every rule with its options, defaults, configuration snippet and examples.
- [Configuration](docs/configuration.md): every key of `jlint.yml`, path patterns, suppressions and editor
  completion.
- [Presets](docs/presets.md): what `jlint:recommended` and `jlint:strict` turn on.
- [JSON Schema](docs/jlint.schema.json) of `jlint.yml` for editors.

These pages are generated from the rule metadata by `./gradlew generateDocs`, and the build fails when they are out
of date, so they always match the code.

## Modules

| Module                | Purpose                                                                            |
|-----------------------|------------------------------------------------------------------------------------|
| `jlint-api`           | The contract rules and tools are written against: rules, findings, fixes, prose.   |
| `jlint-config`        | Loads, validates and merges `jlint.yml`; generates the JSON Schema.                |
| `jlint-doc`           | Parses Javadoc and Markdown comments, extracts prose, converts between styles.     |
| `jlint-engine`        | Parses sources with javac and runs the configured rules.                           |
| `jlint-rules`         | The built-in rule set.                                                             |
| `jlint-grammar`       | Lightweight grammar and spelling rules for comments ([details](jlint-grammar/README.md)). |
| `jlint-languagetool`  | Optional grammar rule backed by LanguageTool ([details](jlint-languagetool/README.md)).   |
| `jlint-report`        | Console, JSON, SARIF and GitHub Actions reporters.                                 |
| `jlint-cli`           | The `jlint` command.                                                               |
| `jlint-gradle`        | The `io.github.stringdotjar.jlint` Gradle plugin.                                  |
| `jlint-gradle-worker` | Runs the linter inside the forked worker process of the Gradle plugin.             |
| `jlint-docs`          | Generates the reference documentation in `docs/`.                                  |

## Building from source

jlint needs JDK 25. With `JAVA_HOME` pointing at a JDK 25 installation, run:

```sh
./gradlew build
```

This compiles every module, runs the tests, checks that the combined test coverage stays at or above 70% of lines
and 60% of branches, builds the Javadoc with every lint check turned on, checks that `docs/` is current, and lints
jlint's own sources with jlint (`./gradlew jlintSelf`). After changing rule metadata, run `./gradlew generateDocs`
and commit the updated `docs/`. The command-line zip is built by `./gradlew :jlint-cli:cliZip`.

[COMPILING.md](COMPILING.md) walks through the setup from a clean machine, and how to try a change on a real project.

## Contributing

Contributions are welcome! Start with [CONTRIBUTING.md](CONTRIBUTING.md); these documents cover the rest:

- [ARCHITECTURE.md](ARCHITECTURE.md): how the modules fit together and how a run works.
- [AGENTS.md](AGENTS.md): the complete rulebook for code style, documentation and Git.
- [AI_GUIDELINES.md](AI_GUIDELINES.md): what AI tools may and may not be used for.
- [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) and [GOVERNANCE.md](GOVERNANCE.md): how we treat each other and how
  decisions are made.

Maintainers find the release steps in [RELEASING.md](RELEASING.md), and the history of changes in
[CHANGELOG.md](CHANGELOG.md).

## License

jlint is released under the [MIT License](LICENSE).
