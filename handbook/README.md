# The jlint handbook

Welcome! This handbook walks you through jlint one small step at a time, from installing it to writing your own
rules. Every page is short, explains *why* something works the way it does before showing *how*, and ends with links
to the previous and next page.

## Who this is for

- **Java developers who have never used a linter.** You will learn what a linter is good for and how to read its
  output.
- **Teams adopting jlint on an existing code base.** Pages 5 and 6 show how to start without fixing thousands of old
  findings first.
- **People who want to extend jlint.** Page 10 builds a complete custom rule, with tests, from scratch.

You need to know a little Java and how to run commands in a terminal. Everything else is explained along the way.

## jlint in one minute

A *linter* reads your source code without running it and points out problems: a typo in a comment, a missing
`{ }`, a field in an odd place, an allocation inside a loop that runs every frame. A compiler only tells you whether
the code is valid; a linter tells you whether it is *good*, by your team's own definition of good.

jlint is a linter for Java with three ideas at its heart:

1. **One YAML file.** Your whole setup lives in `jlint.yml`: which rules run, how strict they are, and where they
   apply. Your editor can autocomplete it.
2. **Two ways to run it.** A Gradle plugin (`./gradlew jlintCheck`) for builds, and a command-line tool
   (`jlint check`) for everything else.
3. **Fixes, not just complaints.** Many rules can correct their own findings (`jlint fix`).

A run looks like this:

```text
$ jlint check
jlint: Typed analysis is off, so these typed rules were skipped: deprecated-usage, link-resolves.
src/main/java/com/example/shop/Cart.java:11:16: error [upper-ell] Use an uppercase 'L' for the suffix of this long literal.
src/main/java/com/example/shop/Cart.java:19:23: warn [need-braces] The body of 'if' needs braces.

2 problems (1 error, 1 warning, 0 infos) in 1 file; 2 can be fixed automatically.
```

## Contents

1. [Installing jlint](01-installing.md): the Gradle plugin and the command-line tool.
2. [Your first configuration](02-first-config.md): `jlint init`, presets, levels, options and editor completion.
3. [Running checks and reading reports](03-running.md): tasks, output, exit codes, SARIF and CI.
4. [Fixing findings automatically](04-fixing.md): `jlint fix`, `jlintFix` and what to watch for.
5. [Suppressions and baselines](05-suppressions-and-baselines.md): silencing one spot, and adopting jlint on an
   existing code base.
6. [Per-path overrides](06-overrides.md): different rules for different folders and modules.
7. [Typed rules](07-typed-rules.md): rules that understand types, and what they cost.
8. [Documentation and grammar](08-docs-and-grammar.md): Markdown docs, spelling and LanguageTool.
9. [Performance rules](09-performance-rules.md): field layout, hot paths, iterators and reflection.
10. [Writing your own rule](10-writing-a-rule.md): a complete custom rule in its own jar.
11. [Troubleshooting](11-troubleshooting.md): what an error means and how to get unstuck.

## Reference pages

The handbook teaches; the reference pages list everything. They are generated from the code, so they always match
the version you run:

- [Rule reference](../docs/rules/README.md): every rule with its options, defaults and examples.
- [Configuration reference](../docs/configuration.md): every key of `jlint.yml`.
- [Presets](../docs/presets.md): what `jlint:recommended` and `jlint:strict` turn on.

---

Next: [Installing jlint](01-installing.md)
