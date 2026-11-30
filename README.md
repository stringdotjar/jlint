# jlint

jlint is a linter for Java source code, configured with a single YAML file. It runs as a Gradle plugin or as a
standalone command-line tool, and checks style, structure, performance, documentation and the grammar of comments.

> **Status: pre-1.0.** The project is being built in the open. The public API, the configuration format and the rule
> set may still change between releases.

## Highlights

- One `jlint.yml` per project, with presets (`jlint:recommended`, `jlint:strict`), per-path overrides and a generated
  JSON Schema for editor completion.
- Rules see the real javac syntax tree (through the public `com.sun.source` API), the raw source text, every comment
  and the extracted prose of Javadoc and Markdown documentation comments.
- Output as console text, JSON, SARIF 2.1.0 or GitHub Actions annotations.
- Third-party rule sets plug in through a `ServiceLoader` interface, exactly like the built-in ones.

## Example configuration

```yaml
extends:
  - jlint:recommended

java: 25

docs:
  style: markdown
  language: en-US

rules:
  line-length:
    level: error
    max: 120

overrides:
  - paths: ["src/test/**"]
    rules:
      line-length: off

exclude:
  - "build/**"
```

## Gradle plugin

```kotlin
plugins {
  java
  id("io.github.stringdotjar.jlint") version "<version>"
}

jlint {
  configFile = layout.projectDirectory.file("jlint.yml") // default: jlint.yml of the root, then project directory
  toolVersion = "<version>"                              // default: the plugin's own version
  typed = false                                          // true gives typed rules the compile classpath
  ignoreFailures = false
  maxWarnings = 10                                       // more warnings than this fail the build
  baseline = layout.projectDirectory.file("jlint-baseline.yml")
  fixPasses = 10
  reports {
    console { required = true }
    json { required = true; outputLocation = layout.buildDirectory.file("reports/jlint/jlint.json") }
    sarif { required = true }
    github { required = true }                           // on by default when GITHUB_ACTIONS=true
  }
}
```

Tasks: `jlint<SourceSet>` (`jlintMain`, `jlintTest`) lint one source set and are cacheable; `jlintCheck` runs all of
them and `check` depends on it. `jlintFix` / `jlintFix<SourceSet>` apply fixes (`--dry-run` prints a diff only), and
`jlintBaseline` / `jlintBaseline<SourceSet>` record the current findings so that only new ones fail. The linter runs in
a forked worker on the project's Java toolchain, with the `jlint` configuration as its class path; add third-party rule
jars to that configuration (`dependencies { jlint("com.example:rules:1.0") }`). The plugin itself targets Java 17, so
Gradle can run on an older JDK than the 25 the linter needs.

## Modules

| Module               | Purpose                                                                         |
|----------------------|---------------------------------------------------------------------------------|
| `jlint-api`          | The contract rules and tools are written against: rules, findings, fixes, prose. |
| `jlint-config`       | Loads, validates and merges `jlint.yml`; generates the JSON Schema.             |
| `jlint-doc`          | Parses Javadoc and Markdown comments, extracts prose, converts between styles. |
| `jlint-engine`       | Parses sources with javac and runs the configured rules.                       |
| `jlint-rules`        | The built-in rule set.                                                          |
| `jlint-grammar`      | Lightweight grammar and spelling rules for comments.                           |
| `jlint-languagetool` | Optional grammar rules backed by LanguageTool.                                 |
| `jlint-report`       | Console, JSON, SARIF and GitHub Actions reporters.                             |
| `jlint-cli`          | The `jlint` command.                                                            |
| `jlint-gradle`       | The `io.github.stringdotjar.jlint` Gradle plugin.                              |
| `jlint-gradle-worker`| Runs the linter inside the forked worker process of the Gradle plugin.         |
| `jlint-docs`         | Generates the rule reference documentation.                                     |

## Building

jlint needs JDK 25. With `JAVA_HOME` pointing at a JDK 25 installation, run:

```sh
./gradlew build
```

This compiles every module, runs the tests, checks that the combined test coverage stays at or above 70% of lines
and 60% of branches, and builds the Javadoc with every lint check turned on.

## License

jlint is released under the [MIT License](LICENSE).
