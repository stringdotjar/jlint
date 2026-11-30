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
