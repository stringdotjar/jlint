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

## Typed rules

Most rules only read the syntax tree. A few rules (`banned-apis`, `deprecated-usage`, `link-resolves` and
`nullability-annotations`) need the compiler to resolve symbols and types, so they only run when typed analysis is
enabled (`typed = true` in the Gradle plugin). Typed analysis starts from an empty class path plus the one you pass, so
give it the compile class path of the sources. When the compiler reports errors while attributing, such as a missing
dependency, the run continues, prints one note with the first few errors, and reports each location as a
`jlint/typed-errors` finding (level `info`) so you know typed results may be incomplete there. A `banned-apis` entry that names a type or member the compiler
cannot resolve is ignored, but the run prints one note that names it, so a typo does not go unnoticed.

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

## Documentation and comment rules

The built-in documentation rules work the same for classic Javadoc comments and for `///` Markdown comments:

| Rule                  | Checks                                                                                   | Fix |
|-----------------------|------------------------------------------------------------------------------------------|-----|
| `missing-javadoc`     | Visible declarations without a documentation comment (`scope`, `kinds`, `skip-overrides`, `skip-simple-accessors`). | no |
| `doc-tags`            | `@param`, `@return` and `@throws` match the declaration; no unknown or duplicate tags.   | no |
| `tag-order`           | Block tags follow the `order` option.                                                    | no |
| `non-empty-tags`      | Block tags have a description.                                                           | no |
| `summary-sentence`    | A one-sentence summary ending in a period (`forbidden-starts`, `single-sentence`).      | no |
| `short-links`         | No fully qualified link targets (`allow-in`, `allow-packages`).                          | no |
| `doc-style`           | Comments use the wanted style (`style`, default `docs.style`).                           | yes, when the conversion is lossless |
| `ascii-prose`         | Plain ASCII and no hyphen as a sentence separator (`allow`, `include-strings`, `hyphen-separator`). | curly quotes, ellipsis |
| `no-section-comments` | No divider comments such as `// ----` (`min-run`).                                       | no |
| `comment-markup`      | No Markdown markup in plain comments.                                                    | no |
| `method-parens`       | Methods declared in the file are written as `name()` in comments (`ignore`).             | no |
| `banned-phrases`      | Configured phrases are avoided (`phrases`, `kinds`); does nothing until configured.      | no |
| `spelling-locale`     | British or American spelling according to `docs.language`.                               | yes |

`jlint:recommended` reports most of them as warnings (`comment-markup` and `method-parens` as info) and leaves
`doc-style` and `banned-phrases` off; `jlint:strict` raises the warnings to errors.

## Command line

Download the release zip (`jlint-<version>.zip`) and put its `bin` directory on your `PATH`, or run the single jar
directly with `java -jar jlint-cli-<version>-all.jar`. Both need Java 25 or newer; the `bin/jlint` and `bin/jlint.bat`
wrappers print a clear error otherwise. The jar contains the engine, the built-in rules and the grammar rules. The
optional LanguageTool rules are not inside it (they are large): add them, and any third-party rule jars, with
`--rules-path`.

```sh
jlint init                                  # write a starter jlint.yml
jlint check                                 # lint the current directory
jlint check --changed                       # only files git reports as modified, added or untracked
jlint check src --format json               # one report on stdout: console (default), json, sarif or github
jlint check --report sarif=build/jlint.sarif --report json=build/jlint.json
jlint check --max-warnings 0                # warnings fail the run too
jlint fix --dry-run                         # print the diff of the safe fixes; exit 1 if there are any
jlint fix --passes 5
jlint baseline                              # record today's findings in jlint-baseline.yml
jlint explain naming                        # options, defaults and examples of one rule
jlint rules --format json                   # every rule
jlint schema --output jlint.schema.json     # JSON Schema of jlint.yml for editor completion
```

Exit status: `0` when clean (or only warnings within `--max-warnings`), `1` when there are lint errors (or a dry
run would change files), `2` for bad usage, an invalid configuration or an I/O problem.

Global options work with every command: `--config <file>` (default: the closest `jlint.yml` or `jlint.yaml`,
searching upward from the base directory), `--base-dir <dir>` (default: the current directory), `--cache-dir <dir>`
and `--no-cache` (the default cache is `<base-dir>/build/jlint-cache` when a `build` directory exists, otherwise a
per-project directory under the system temp directory), `--rules-path <jars>` (a jar, a directory of jars or a list
separated by the path separator), `--quiet` and `--version`. Run `jlint <command> --help` for the options of a
command.

Reports: every `--format` without a following `--output` is printed to stdout (one at most, console by default),
`--output <file>` writes the `--format` just before it to a file, and `--report <format>=<file>` is shorthand for
that pair. For the typed rules pass `--typed`, or just `--classpath <path-list>` (which implies it), and
`--release <n>`. `--rule <id>` (repeatable) runs only the named rules, still using their configured options.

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
and 60% of branches, builds the Javadoc with every lint check turned on, and lints jlint's own sources with jlint
(`./gradlew jlintSelf`, configured by the `jlint.yml` in the repository root).

## License

jlint is released under the [MIT License](LICENSE).
