{{generated}}

# Configuration

A project configures jlint with one YAML file, {{files}}. This page describes every key of that file. For the
rules themselves, see the [rule reference](rules/README.md); for what the presets turn on, see [presets](presets.md).

## Where jlint looks for the file

- **Command line:** the closest {{files}}, searching upward from the base directory (the current directory, or
  `--base-dir`). `--config <file>` names a file directly.
- **Gradle plugin:** {{files}} in the root project directory, then in the project directory. The `configFile`
  property of the `jlint { }` block names a file directly.

Without a file, jlint behaves as if the file were empty, which means the `jlint:recommended` preset. Run
`jlint init` to write a commented starter file.

The file is YAML 1.2. jlint checks every key and value when it loads: an unknown key, rule, option or level is an
error that points at the line and column, usually with a "did you mean" suggestion, so a typo never goes unnoticed.

## A complete example

```yaml
# yaml-language-server: $schema=https://raw.githubusercontent.com/stringdotjar/jlint/master/docs/jlint.schema.json
extends:
  - jlint:recommended
  - config/jlint-team.yml          # another file, relative to this one

java: 25

docs:
  style: markdown
  language: en-US

rules:
  naming: error                    # only the level
  field-layout:                    # the level and options
    level: warn
    sort-by: [tier, access, static, final]

overrides:
  - paths: ["src/test/**"]
    rules:
      missing-javadoc: off

exclude:
  - "**/build/**"
  - "src/generated/**"

baseline: jlint-baseline.yml

grammar:
  words:
    - mixin
  languagetool:
    enabled: false
```

## Top-level keys

Every key is optional. The table is generated from the JSON Schema of the file, so it always matches the version of
jlint these pages were built for.

{{keys}}

## How the layers merge

A configuration is built from layers, applied in this order. A later layer wins for the settings it names:

1. Every rule starts at `off`, with the default value of every option.
2. The `extends:` entries, in order. Each one is fully resolved, including its own `extends:`, before the next.
3. The file itself.
4. For each linted file, every `overrides:` block whose paths match it, in order.

Within a layer, `naming: error` only changes the level of the rule, and a mapping such as
`missing-javadoc: { level: error, scope: public }` changes the level (when `level` is present) and the options it
names, leaving every other option as it was. The lists `exclude:`, `grammar.words` and `overrides:` add up across layers;
every other setting is replaced by the last layer that sets it. All path patterns are relative to the directory of
the main file.

## `extends`

A list of presets and other configuration files, applied in order before the file itself.

- An entry that starts with `jlint:` names a preset. The built-in presets are {{presets}}.
- Any other entry is the path of another YAML file, relative to the file that names it. That file may extend further
  files and presets. A cycle is an error.

When the main file has no `extends:` key at all, it behaves as if it said `extends: [jlint:recommended]`. Write
`extends: []` to start with every rule off. Files that are extended never get this implicit preset.

## `rules`

A mapping from rule id to either a level or a mapping of the level and options. The levels are {{levels}}:

| Level   | Meaning                                                                                                   |
|---------|-----------------------------------------------------------------------------------------------------------|
| `off`   | The rule does not run.                                                                                    |
| `info`  | Findings are reported but never fail the run.                                                             |
| `warn`  | Findings are reported. They fail the run only beyond the warning limit (`--max-warnings` on the command line, `maxWarnings` in Gradle). |
| `error` | Findings fail the run.                                                                                    |

```yaml
rules:
  need-braces: error           # a level
  missing-javadoc:             # a level and options
    level: warn
    scope: public
  no-star-imports: off         # turn a preset rule off
  banned-types:                # the presets leave this rule off until it is configured
    level: error
    types: [java.util.Vector]
```

A mapping without `level` keeps the level from the earlier layers, which is `off` for rules that the presets do not
enable. Option names are kebab-case and `level` is reserved. Each rule's page lists its options, their types and defaults,
and a snippet with every option. `jlint explain <rule-id>` prints the same in a terminal. A rule may check its
option values when the configuration loads, so an impossible value is reported at its line, not in the middle of a
run.

## `overrides`

A list of blocks that change rule settings for some paths only. Each block has `paths`, a non-empty list of
[path patterns](#path-patterns), and `rules`, written like the top-level `rules:`.

```yaml
overrides:
  - paths: ["src/test/**", "**/*Test.java"]
    rules:
      missing-javadoc: off
      naming:
        level: info
  - paths: ["src/main/java/com/example/legacy/**"]
    rules:
      need-braces: warn
```

Every block whose patterns match a file applies to it, in the order written, after the top-level `rules:`. A block
only changes what it names, so the levels and options it leaves out still come from the layers before it.

## `exclude`

A list of [path patterns](#path-patterns). Matching files are never linted, even when they are named on the command
line or belong to a Gradle source set.

```yaml
exclude:
  - "**/build/**"
  - "src/main/java/**/generated/**"
```

## Path patterns

`exclude:`, `overrides:` and rule options that list files, such as `allow-in`, use the same glob syntax. A pattern
is matched against the whole path of a file relative to the directory of the configuration file, written with
forward slashes on every operating system, such as `src/main/java/com/example/Foo.java`.

| Pattern     | Matches                                                                                        |
|-------------|------------------------------------------------------------------------------------------------|
| `*`         | Any run of characters within one path segment.                                                 |
| `**`        | Any run of characters across segments. `**/` also matches no directory at all, so `**/Foo.java` matches `Foo.java` in every directory, including the top one. |
| `?`         | One character other than `/`.                                                                  |
| `[abc]`     | One character in the set. Ranges such as `[a-z]` work too.                                     |
| `[!abc]`    | One character not in the set.                                                                  |
| `{a,b}`     | Either alternative. Alternatives cannot be nested.                                             |
| `\`         | Makes the next character literal.                                                              |

A leading `./` or `/` is ignored, because patterns are always relative. There is no implicit "anywhere in the tree"
match: `Foo.java` only matches a file at the top, and `**/Foo.java` matches it everywhere. Quote patterns that start
with `*`, `[` or `{` in YAML, because those characters mean something else at the start of a plain YAML value.

## `baseline`

The path of a baseline file, relative to the configuration file. A baseline records the findings a project already
has, so that only new findings fail the run. This is how a large existing code base adopts jlint, or a stricter
rule, without fixing everything first.

The setting is optional. Without it, jlint uses `jlint-baseline.yml` in the directory of the configuration file when
that file exists, and says so in a note, so `jlint baseline` and `jlint check` agree on the file without any
configuration. Set `baseline:` only to choose another name or place.

- Command line: `jlint baseline` writes the configured file, or `jlint-baseline.yml` next to the configuration file;
  `--output <file>` writes another file. `jlint check --baseline <file>` (and the same option of `jlint fix`) uses
  another file for one run, and `--no-baseline` ignores the baseline for one run.
- Gradle: `./gradlew jlintBaseline` records into the file named by the `baseline` property of the `jlint { }`
  block, else the one named here, else `jlint-baseline.yml` next to the configuration file. Tasks that share one file
  (the subprojects of a build) each replace only the entries of their own files, under a lock, so one shared baseline
  works for a multi-project build. Setting `useBaseline = false` in the `jlint { }` block turns the baseline off for
  the check and fix tasks.

Each entry records the file, the rule, the message and a hash of the offending line. Matching uses the hash, not the
line number, so findings stay matched while other lines move or the line is re-indented; changing the line itself
makes its finding new again. Fix a recorded finding and record the baseline again to shrink it.

## `java`

The Java release the sources target, a whole number of at least 8. The default is {{java-default}}. The parser uses
it to decide which language features are valid, so a record is a parse error under `java: 11`.

## `docs`

Settings for documentation comments.

- `docs.style` is the form of documentation comments the project writes, one of {{styles}}. The default is
  {{style-default}}. `markdown` means `///` comments (Java 23 and later), `classic` means `/** */` comments with
  HTML, and `either` accepts both. Rules such as `doc-style` read it.
- `docs.language` is the BCP 47 language tag of comments and documentation. The default is {{language-default}}.
  The spelling and grammar rules read it; `spelling-locale` uses it to choose between British and American
  spelling.

## `grammar`

Settings shared by the spelling and grammar rules.

- `grammar.words` is a list of extra words that every spelling and grammar rule accepts, such as project names
  and jargon. Lists from every layer add up.
- `grammar.languagetool.enabled` turns on the optional `languagetool` rule, which checks grammar with LanguageTool.
  The rule lives in the separate `jlint-languagetool` module because it is large. The Gradle plugin adds that
  module by itself when this key is `true`; on the command line, pass its jars with `--rules-path`.

## Suppressing findings

Turn a rule off for one spot in the code, instead of for whole files, with a comment or an annotation:

```java
int x = compute(); // jlint:ignore one-var-per-declaration, naming -- generated table layout

// jlint:ignore need-braces -- the guard reads better on one line
if (done) return;

@SuppressWarnings("jlint:naming")
void LegacyName() {}

@SuppressWarnings({"jlint:all", "unchecked"})
class Generated {}
```

- **Comment form:** `// jlint:ignore <rule-ids> -- <reason>`. Ids are separated by commas, and the reason after
  ` -- ` is required. A comment that trails code applies to findings that start on its line; a comment on a line of
  its own applies to the next line of code. Only `//` comments are directives.
- **Annotation form:** `@SuppressWarnings("jlint:<rule-id>")` on a class, method, field or variable applies to the
  whole declaration. No reason is needed. Strings without the `jlint:` prefix are left to the compiler.
- `all` stands for every rule. A suppression that does not suppress anything is reported by
  [`jlint/unused-suppression`](rules/jlint--unused-suppression.md), and a malformed one by
  [`jlint/suppression`](rules/jlint--suppression.md). The engine's own findings, such as parse errors, cannot be
  suppressed.

## Editor completion

jlint publishes a JSON Schema of `jlint.yml`. With it, editors that understand YAML complete keys, rule ids, option
names and values, show the description of each rule and option, and flag mistakes while you type.

The schema of the built-in rules is in this repository at [`docs/jlint.schema.json`](jlint.schema.json). To include
third-party rules, generate it yourself, so it lists exactly the rules your project has:

```sh
jlint schema --output jlint.schema.json
jlint schema --rules-path libs/ --output jlint.schema.json   # with third-party rule jars
```

Then point your editor at it in one of these ways:

- **Modeline**, which works in every editor that uses the YAML language server (VS Code with the YAML extension,
  Neovim, Helix, Zed and others): put this comment on the first line of `jlint.yml`.

  ```yaml
  # yaml-language-server: $schema=./jlint.schema.json
  ```

  The path is relative to `jlint.yml`. A URL works too, such as
  `https://raw.githubusercontent.com/stringdotjar/jlint/master/docs/jlint.schema.json`.
- **VS Code settings**, to map the schema once for the whole workspace, in `.vscode/settings.json`:

  ```json
  {
    "yaml.schemas": {
      "./jlint.schema.json": ["jlint.yml", "jlint.yaml"]
    }
  }
  ```

- **IntelliJ IDEA:** open *Settings*, then *Languages & Frameworks*, *Schemas and DTDs*, *JSON Schema Mappings*. Add
  a mapping with the schema file (or its URL), schema version 2020-12, and the file names `jlint.yml` and
  `jlint.yaml`.
