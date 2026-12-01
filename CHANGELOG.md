# Changelog

All notable changes to jlint are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses
[Semantic Versioning](https://semver.org/).

## 1.0.0

The first stable release.

### Added

- **Gradle plugin** `io.github.stringdotjar.jlint`. It adds `jlint<SourceSet>`, `jlintFix<SourceSet>` and
  `jlintBaseline<SourceSet>` tasks for each source set, plus `jlintCheck`, `jlintFix` and `jlintBaseline`, and hooks
  `jlintCheck` into `check`. The linter runs in a forked worker on the project's Java toolchain. The `jlint { }`
  block sets `configFile`, `toolVersion`, `typed`, `ignoreFailures`, `maxWarnings`, `baseline`, `useBaseline`,
  `cacheDir`, `fixPasses` and the default `reports`, and third-party rule jars go into the `jlint` configuration.
- **Command-line tool** `jlint` with the commands `check`, `fix`, `baseline`, `init`, `explain`, `rules` and `schema`, shipped as
  a single runnable jar (`jlint-cli-1.0.0-all.jar`) and as a zip with `bin/jlint` and `bin/jlint.bat` wrappers.
  Exit status is `0` for a clean run, `1` for errors and `2` for bad usage or an invalid configuration. Options
  include `--changed` (only the files git reports as changed), `--rule` (run one rule), `--report <format>=<file>`,
  `--max-warnings`, `--typed` with `--classpath`, and the global `--config`, `--base-dir`, `--rules-path`,
  `--cache-dir`, `--no-cache` and `--quiet`.
- **YAML configuration** in one `jlint.yml`: the `jlint:recommended` and `jlint:strict` presets, `extends`, per-rule
  levels and options, per-path `overrides`, `exclude` patterns, and a generated JSON Schema so editors complete rule
  ids and options.
- **46 built-in rules** in six categories: Style (11), Structure (6), Correctness (6), Performance (3),
  Documentation (13) and Grammar (7). 17 of them offer safe automatic fixes. Every rule has a generated reference
  page with its options, defaults and examples in `docs/rules/`.
- **Typed tier.** Four rules (`banned-apis`, `deprecated-usage`, `link-resolves` and `nullability-annotations`)
  resolve symbols and types. They run only when typed analysis is turned on and are skipped otherwise.
- **Grammar and spelling checks** for comments and documentation: lightweight rules in `jlint-grammar`
  (`spelling`, `article-agreement`, `repeated-word`, `sentence-case`, and more) and an optional `languagetool` rule
  backed by LanguageTool (`jlint-languagetool`).
- **Markdown Javadoc support.** `///` documentation comments are parsed next to classic Javadoc, so documentation
  rules work on both styles.
- **Suppressions** with a required reason, and rules that report unknown or unused suppressions.
- **Baselines** (`jlint baseline`, `jlintBaseline`) so a large code base can adopt jlint without fixing every
  existing finding first. A `jlint-baseline.yml` next to `jlint.yml` is used without any setting (a note says so),
  `--no-baseline` and `useBaseline = false` turn it off, and in a multi-project Gradle build all subprojects record
  into one shared file, each replacing only its own entries under a file lock.
- **Safe fixes** with `jlint fix` and `./gradlew jlintFix`, including a `--dry-run` (`--preview` in
  Gradle, because Gradle keeps `--dry-run` for itself) that prints a diff.
- **Incremental cache** that skips files that did not change.
- **Notes**, one-line remarks about the whole run (such as skipped typed rules or the baseline file in use) that are
  printed once, never fail the run, and are hidden by `--quiet`. Rules add them with `RuleContext.note(...)`.
- **Reports** as console text, JSON, SARIF 2.1.0 and GitHub Actions annotations.
- **Extension point** for third-party rule sets through the `RuleProvider` service interface.
- **Scoped tag checks.** `doc-tags` takes the options `scope` (default `public`) and `skip-overrides` (default on),
  so internal helpers and overriding methods are not forced to repeat every tag.
- **Package bans.** The `apis` option of `banned-apis` accepts packages: `java.lang.foreign` or `java.lang.foreign.*`
  for the types of one package, and `java.lang.foreign.**` to include its subpackages.
- **Handbook.** A beginner-friendly guide in `handbook/` that covers installing, configuring, running and fixing,
  suppressions and baselines, overrides, typed rules, documentation and grammar checks, performance rules, writing a
  custom rule, and troubleshooting.
