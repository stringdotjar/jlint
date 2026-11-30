# jlint (instructions for contributors and AI agents)

jlint is a YAML-configured linter for Java sources, delivered as a Gradle plugin and a command-line tool. This file
is the rulebook for everyone changing the code. Read it fully before your first change.

jlint is a generic tool. Never mention other projects, products or games by name anywhere in the repository: code,
docs, tests, resources, commit messages.

## Module map

| Module               | Package (`io.github.stringdotjar.jlint.*`) | Depends on                       |
|----------------------|--------------------------------------------|----------------------------------|
| `jlint-api`          | `api`                                      | nothing (JDK only)               |
| `jlint-config`       | `config`                                   | api, SnakeYAML Engine            |
| `jlint-doc`          | `doc`                                      | api                              |
| `jlint-report`       | `report`                                   | api                              |
| `jlint-engine`       | `engine`                                   | api, config, doc                 |
| `jlint-rules`        | `rules`                                    | api, doc                         |
| `jlint-grammar`      | `grammar`                                  | api, doc                         |
| `jlint-languagetool` | `languagetool`                             | grammar (and LanguageTool)       |
| `jlint-cli`          | `cli`                                      | engine, report, rules, grammar   |
| `jlint-gradle`       | `gradle`                                   | engine, report, rules, grammar   |
| `jlint-docs`         | `docs`                                     | api, config; every rule module   |

Dependency rules:

- Dependencies only point down this table. `jlint-api` never depends on another module.
- Rule modules (`rules`, `grammar`, `languagetool`) never depend on `config`, `engine` or `report`. They only see the
  API, and they reach users through a `RuleProvider` registered in
  `META-INF/services/io.github.stringdotjar.jlint.api.RuleProvider`.
- Rule modules may ship preset fragments as resources named `jlint/presets/<name>.yml` (for example
  `recommended.yml` or `strict.yml`). The config module merges every fragment it finds, so a rule module never needs
  to edit the presets inside `jlint-config`.
- Use only the exported `com.sun.source.*` javac API. Never use `com.sun.tools.javac.*` internals.

## Shared build setup (do not change casually)

- `settings.gradle.kts` already registers every module, and `build-logic` holds the convention plugins:
  `jlint.java-conventions` (toolchain 25, compiler flags, JUnit, JaCoCo, strict Javadoc), `jlint.publishing`
  (Maven Central through the vanniktech plugin), and the combinations `jlint.java-library`, `jlint.application` and
  `jlint.gradle-plugin`. A module's own `build.gradle.kts` only adds its dependencies and module-specific settings.
- Library versions live in `gradle/libs.versions.toml`. Add a version there instead of hard-coding it.
- There are no `module-info.java` files. Modules are plain class-path jars with an `Automatic-Module-Name` manifest
  entry (`io.github.stringdotjar.jlint.<module>`), because JPMS fights with the Gradle plugin, with test class paths
  and with the non-modular javac tree API on the class path.
- Every package has a `package-info.java` annotated with `@NullMarked` (JSpecify). Mark nullable types with
  `@Nullable`.

## Finishing a change

Run the full build before committing. It compiles everything, runs every test, checks the coverage floor and builds
Javadoc with all lint checks as errors:

```sh
./gradlew build
```

- `build` also runs `jlintSelf`, which lints the main sources of every module with jlint itself, using the `jlint.yml`
  in the repository root. Warnings fail it. `./gradlew jlintSelfFix` applies the safe automatic fixes. Fix real
  findings; suppress one only for a genuine false positive, with a reason, and report the false positive.
- The root `test` and `check` tasks verify the aggregated coverage of all modules: at least **70% of lines** and
  **60% of branches**. A module whose only source is `package-info.java` contributes nothing and is skipped by
  Javadoc.
- New or changed logic needs tests that check what its Javadoc promises (normal cases, edge cases and documented
  exceptions). If code behaves differently from its Javadoc, fix it or report it; never write a test that locks in a
  bug.
- Run only one Gradle build at a time; the maintainer's machine is slow.

## Java style

- Target Java 25. Prefer records, sealed types, pattern matching and switch expressions over older patterns.
- Two-space indentation, 120 columns, LF line endings (see `.editorconfig`).
- Import every type explicitly. No star imports and no fully qualified class names in code or in `{@link}` tags.
- No reflection. Standard Java collections are fine (this is a build-time tool).
- Empty method bodies stay on one line: `public void hook() {}`.
- Prefer short, clear names; when a short name needs context, explain it in Javadoc instead of lengthening it.

### Member order

1. Fields
2. Constructors, fewest parameters first
3. Methods, overloads ordered fewest parameters first
4. Simple getters and setters
5. Inner classes, then inner interfaces, then inner enums

### Field order

Order fields by alignment tier first, then by modifier:

1. Tier: `long` and `double`, then `int`, `float` and references, then `short` and `char`, then `boolean` and `byte`.
2. Within a tier, modifiers in this order: `public`, `protected`, package-private, `private`, then `static` before
   instance, then `final` before non-final.

## Documentation

- Every public type and member has Javadoc that starts with one summary sentence, followed by detail paragraphs.
  Use `@param`, `@return` and `@throws` wherever they apply. Javadoc runs with `-Xdoclint:all` and warnings fail the
  build.
- Write like a beginner-friendly handbook: explain why before how, and add a short usage example to central APIs.
- ASCII only in source files and comments: no em or en dashes, fancy quotes, arrows or emojis. Never use a hyphen as
  a sentence separator; hyphens are only for compound words. American English.
- No section-divider comments such as `// ----`. Organize code so it does not need them.
- In plain comments, write method names with parentheses (`scan()`, `report(...)`) and no Markdown.
- Every source file except `package-info.java`, `module-info.java` and build scripts starts with this header:

  ```java
  /*
   * Copyright (c) 2026 stringdotjar
   *
   * Licensed under the MIT License. See LICENSE in the project root.
   */
  ```

- When a change affects public behavior, update `README.md` or other Markdown docs in the same change.
- `docs/` is generated from code by `./gradlew generateDocs` (rule pages, presets, configuration reference and
  schema). Never edit it by hand: change the rule metadata or the template in `jlint-docs`, regenerate and commit.
  `check` fails while `docs/` is out of date.

## Key API decisions

- A `Rule` is a stateless factory; `start(RuleContext)` returns a per-file `FileCheck` (or `null`). The engine walks
  each tree once and calls `enter`/`leave` for the `Tree.Kind`s a check asks for. Rule instances may be used from
  several threads at once; per-file state lives in the `FileCheck`.
- Rules never pick their level. They call `RuleContext.report(...)` and the engine applies the configured level.
- Offsets are zero-based UTF-16 indexes into the source; lines and columns are one-based, and a tab counts as one
  column (`LineIndex`). Do not use javac's `LineMap` for printed columns, because it expands tabs.
- `SourceComment.text()` is the raw comment including delimiters. `Prose` is the cleaned natural-language text with a
  per-character map back to source offsets.
- A rule checks its option values when the configuration loads by overriding `Rule.validate(RuleOptions)`; the loader
  turns what it returns into configuration problems at the position of the option. A rule may call
  `RuleContext.note(...)` for a remark about the whole run (equal notes are merged and never fail the run).
- Rule ids and option names are kebab-case. Third-party rule ids use a `namespace/` prefix. The option name `level`
  is reserved.

## Git

- Small, focused commits. Titles are short, in the present tense, at most 72 characters, with no prefixes such as
  `feat:` or `fix:` (for example "Add the line-length rule").
- Never add a `Co-Authored-By` trailer or any other co-author tag.
- Do not commit IDE files (`.idea/` and similar are ignored).
