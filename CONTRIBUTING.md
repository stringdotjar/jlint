# Contributing to jlint

We welcome contributions! Whether you're fixing bugs, adding new rules, or improving documentation, your help is
appreciated. To keep the process smooth for everyone, please follow these guidelines.

> [!TIP]
> You can learn more about how jlint is put together and how to build and try it locally in the
> [Project Structure](ARCHITECTURE.md) and [Compiling](COMPILING.md) documents.

> [!IMPORTANT]
> Read our guidelines on AI usage [here](AI_GUIDELINES.md), and our [Code of Conduct](CODE_OF_CONDUCT.md).

The complete rulebook for code style, documentation and the Git workflow is [AGENTS.md](AGENTS.md). This page is the
friendly overview; when the two disagree, `AGENTS.md` wins.

## Java runtime (JDK 25, Eclipse Temurin)

jlint targets **Java 25**. For **local development and Gradle**, use
**[Eclipse Temurin 25](https://adoptium.net/temurin/releases/?version=25)** (the Adoptium distribution of OpenJDK).
Temurin is a well-tested, freely available HotSpot build with strong community support and broad platform coverage.
If `java -version` mentions **Temurin** or **OpenJDK**, you are on a compatible build.

CI uses **Eclipse Temurin 25** through GitHub Actions, so builds match that recommendation.

**Gradle plugin note:** the `jlint-gradle` module compiles for **Java 17**, because the Gradle daemon of a user's
project may run an older JDK. Code in that module must not use library APIs newer than Java 17, and it must never load
a linter class directly; the linter runs in a forked Java 25 worker (see [ARCHITECTURE.md](ARCHITECTURE.md)).

Full installation steps for Windows, macOS, and Linux are in [COMPILING.md](COMPILING.md).

## Automated tests

Each module keeps its tests next to its sources, in `src/test/java`, in the same package as the class they cover.
They use JUnit 6 (Jupiter).

- **Rules** are tested with `RuleHarness` (in `jlint-rules`, package `rules.testing`). You write a small Java source
  and mark each line that should get a finding with a `// expect: rule-id` comment, then call `assertFindings(...)`.
  `assertClean(...)` and `assertFix(...)` cover sources without findings and the result of the automatic fixes.
- **The command line** is tested by running `Main` against a temporary project.
- **The Gradle plugin** is tested with Gradle TestKit against a local test repository that the build publishes the
  linter modules to first.

Run every test, in every module, with `./gradlew test`. That root task also checks the coverage floor: **70% of the
lines** and **60% of the branches** across all modules.

New or changed logic needs tests that check what its Javadoc promises (normal cases, edge cases and documented
exceptions), not tests that only run lines to raise the number. If code behaves differently from its Javadoc, fix it
or report it; never write a test that locks in a bug.

## Workflow

To keep the code base stable, we follow a simple branching model:

1. **Target branch**: All pull requests must be made against the `master` branch.
2. **Build checks**: Your pull request **MUST** pass `./gradlew build`, which CI runs on every push. If the build
   fails, **the pull request will not be considered for merging until the issues are resolved.**
3. **Commit messages**: Keep them short (at most 72 characters), descriptive and in the present tense, with no
   prefixes such as `feat:` or `fix:` (for example "Add the line-length rule", not "Added the line-length rule"). If
   the change fixes an issue, reference it (for example "Fix the column after a tab (#123)").
4. **Scope**: One logical change per pull request. A large feature can be split into smaller, reviewable pull
   requests (for example the API first, then the rule).
5. **Discussion**: For large or breaking changes, open a discussion first (see [GOVERNANCE.md](GOVERNANCE.md)). For
   bugs, feel free to open a pull request directly if the fix is clear.

## Coding Standards

jlint aims to be a high-quality tool, and it lints its own sources: `./gradlew build` runs `jlintSelf` over every
module with the [`jlint.yml`](jlint.yml) in the repository root, and warnings fail the build. Running
`./gradlew jlintSelfFix` applies the safe automatic fixes for you.

### Formatting

We use [EditorConfig](https://editorconfig.org) to keep indentation, line endings, and basic whitespace consistent
across editors. The project root contains a `.editorconfig` file that defines:

- **Charset**: UTF-8
- **Line endings**: LF (CRLF only for `.bat` files)
- **Final newline**: Insert at end of file
- **Trailing whitespace**: Trim (except in Markdown, where it is left for line breaks)
- **Indentation**: 2 spaces (no tabs)
- **Line length**: 120 characters

EditorConfig only controls how your editor behaves when you type or save. It does **not** run a full code formatter,
so enable EditorConfig support in your editor and match the style of the file you are editing.

#### IntelliJ setup

- Go to **Settings -> Editor -> Code Style** and enable **"Enable EditorConfig support"** (on some versions it is
  under **Settings -> Editor -> General**).
- Use the **Project** code style scheme so EditorConfig takes precedence over personal or IDE defaults.

#### Style rules (match the codebase)

- **Indentation**: 2 spaces (no tabs).
- **Line length**: Stay within 120 characters. Break long lines at natural points (after a comma, before an
  operator).
- **Braces**: Opening brace on the same line as the declaration (K&R style). Empty bodies stay on one line:
  `public void hook() {}`.
- **Imports**: Import every type explicitly. No star imports and no fully qualified class names in code or in
  `{@link}` tags.
- **Order**: Fields first (ordered by size, then by modifier), then constructors, methods, simple getters and
  setters, and finally inner classes, interfaces and enums. [AGENTS.md](AGENTS.md) has the exact order and an
  example.
- **Header**: Every source file except `package-info.java` and build scripts starts with the MIT copyright header.

### Naming and Style

- **Types**: PascalCase for classes, interfaces, records and enums (for example `FileCheck`, `RuleContext`).
- **Methods and variables**: camelCase. Prefer short, clear names; when a short name needs context, explain it in
  Javadoc instead of lengthening it.
- **Constants**: UPPER_SNAKE_CASE for static final constants.
- **Rule ids and option names**: kebab-case (for example `need-braces`, `max-length`). Third-party rule ids use a
  `namespace/` prefix, and the option name `level` is reserved.
- **Modern Java**: Prefer records, sealed types, pattern matching and switch expressions over older patterns.
- **Nullability**: Every package is `@NullMarked` (JSpecify); mark nullable types with `@Nullable`.

### When to Add Comments and Javadoc

**Javadoc:**

- **Every public type and member** has Javadoc, because Javadoc runs with `-Xdoclint:all` and warnings fail the
  build. It starts with one summary sentence, followed by detail paragraphs.
- **What to include**: `@param` for every parameter, `@return` when the method returns a value, and `@throws` when it
  can throw. Use `{@link ClassName}` with an import, and `{@code ...}` for code.
- **Tone**: Write like a beginner-friendly handbook. Explain why before how, and give central APIs a short usage
  example.
- **ASCII only**: no em or en dashes, fancy quotes, arrows or emojis. Never use a hyphen as a sentence separator.
  American English.

**Inline comments:**

- **Complex logic**: Explain *why* something is done when the reason is not obvious from the code.
- **Plain text**: No Markdown in plain comments. Write method names with parentheses (`scan()`, `report(...)`).
- **Avoid noise**: Don't comment the obvious, don't leave commented-out code, and don't use section-divider comments
  such as `// ----`.

**Example of good Javadoc on a public method** (from `RuleContext`):

```java
/**
 * Reports a finding over a range of the source.
 *
 * @param message a sentence describing the problem
 * @param start the offset of the first character of the problem
 * @param end the offset just after the last character of the problem
 * @param fix an automatic correction, or {@code null}
 * @throws IllegalArgumentException if the range is invalid or outside the source, or the message is blank
 */
void report(String message, int start, int end, @Nullable Fix fix);
```

### Code Quality

- **Single responsibility**: Keep methods and classes focused.
- **One tree walk**: A rule asks the engine for the `Tree.Kind`s it needs instead of walking the tree itself, so every
  file is visited once no matter how many rules run.
- **Stateless rules**: A `Rule` may be used from several threads at once. Keep per-file state in the `FileCheck`.
- **No reflection** and **no deprecated APIs**. Use only the exported `com.sun.source.*` javac API, never
  `com.sun.tools.javac.*` internals.
- **Standard Java collections are fine**: jlint is a build-time tool.
- **Dependencies point down** the module table in [AGENTS.md](AGENTS.md). Rule modules only see `jlint-api` (and
  `jlint-doc`), never the configuration, the engine or the reporters.

### Documentation

- When a change affects public behavior, update `README.md`, the [handbook](handbook/README.md) and other Markdown
  docs in the same change.
- Never edit [`docs/`](docs) by hand. It is generated from the rule metadata by `./gradlew generateDocs`; change the
  metadata or the template in `jlint-docs`, regenerate, and commit the result. The build fails while `docs/` is out
  of date.

## Creating a Pull Request

A good pull request is easy to review and merge.

- **Title**: Past tense, describing only the one change (for example "Added the line-length rule"). Titles are used
  in the changelog when a release is made.
- **Description**: Explain *what* was changed and *why*. If the pull request relates to an issue, reference it (for
  example "Fixes #123"). For new rules and options, describe the intended use and whether they are in a preset.
- **Self-review**: Before submitting, run `./gradlew build` and fix every failure.
- **Tests**: New rules, options and fixes come with tests. For bug fixes, add a test that fails without the fix.
- **Review feedback**: Address review comments in new commits. Keep the discussion focused and update the description
  if the scope changes.
- **Size**: Keep pull requests small and focused. A pull request with thousands of changed lines will be closed.
