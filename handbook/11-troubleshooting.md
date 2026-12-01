# 11. Troubleshooting

Previous: [Writing your own rule](10-writing-a-rule.md) | Next: [Handbook home](README.md)

Something went wrong? Find the message you see below. Each entry says what it means and what to do about it.

## "Invalid jlint configuration"

```text
Invalid jlint configuration:
  /home/me/shop/jlint.yml:4:3: Unknown rule 'need-brace'. Did you mean 'need-braces'?
  /home/me/shop/jlint.yml:6:12: Unknown level 'warning' for rule 'missing-javadoc'; expected one of off, info, warn, error. Did you mean 'warn'?
  /home/me/shop/jlint.yml:7:5: Rule 'missing-javadoc' has no option 'scop'. Did you mean 'scope'?
  /home/me/shop/jlint.yml:2:5: Unknown preset 'jlint:recomended'. Did you mean 'recommended'?
```

jlint checks the whole configuration before it lints anything, and stops (exit status `2`) when something is wrong.
Every problem is listed at once, with the file, line and column, and usually a suggestion. Fix them and run again.

To catch these while you type instead, set up [editor completion](02-first-config.md#autocomplete-in-your-editor).

If the unknown rule is one of your own or a third-party rule (it has a `namespace/` in its id), jlint is missing the
jar that provides it: add `--rules-path` on the command line, or the `jlint` dependency in Gradle (see
[page 10](10-writing-a-rule.md)).

## `jlint/parse-error`

```text
src/main/java/com/example/shop/Price.java:4:8: error [jlint/parse-error] records are not supported in -source 11
  (use -source 16 or higher to enable records)
```

jlint could not parse the file, so no other rule ran on it. Two common causes:

- **The code really does not compile.** Fix it first; the compiler will tell you the same.
- **`java:` in `jlint.yml` is lower than the Java version the code uses.** The message above came from a record in a
  project that says `java: 11`. Set `java:` to the release you compile for. On the command line, `--release` overrides
  it for one run.

## `jlint/rule-crash`

A rule threw an exception while checking a file. That is a bug in the rule, not in your code. The other rules still
ran on the file, and the crashed rule is simply skipped there. What to do:

1. Report it, with the message and, if you can, a small file that triggers it. For built-in rules, open an issue at
   <https://github.com/stringdotjar/jlint/issues>; for third-party rules, tell their authors.
2. Until it is fixed, turn the rule off for the affected files with an [override](06-overrides.md). The finding
   itself can't be suppressed, because it is not about your code.

## Old results, or something changed but jlint didn't notice

jlint caches the findings of each file and only rechecks files that changed (or whose settings changed). The cache
is careful, but if you suspect it, clearing it is always safe:

```sh
jlint check --clear-cache   # delete the cache, then run
jlint check --no-cache      # run without reading or writing the cache
```

The command-line tool keeps the cache in `build/jlint-cache` when the base folder has a `build` folder, and in a
`jlint-cache` folder in your system's temporary folder otherwise; `--cache-dir` picks another place. Gradle keeps it
in `build/jlint-cache`, one subfolder per task, so `./gradlew clean` clears it; `cacheDir` in the `jlint { }` block
picks another place.

## A finding that is wrong (a false positive)

Every rule tries hard to stay quiet when it isn't sure, but no rule is perfect. When a finding is simply wrong:

1. Suppress it at that spot, and say why, so the next reader understands:

   ```java
   // jlint:ignore naming -- the name must match the column of the CSV export
   static final int unit_price = 3;
   ```

   For a word the `spelling` rule doesn't know, add it to `grammar.words` instead (see
   [page 8](08-docs-and-grammar.md#spelling-and-your-own-words)). See [page 5](05-suppressions-and-baselines.md) for
   all the ways to suppress.
2. Report it, so it can be fixed for everyone: open an issue at <https://github.com/stringdotjar/jlint/issues> with
   the smallest piece of code that shows the problem, your `jlint.yml` (or the relevant rule settings), and the
   output of `jlint --version`.

If a rule is wrong for a whole part of your project, an [override](06-overrides.md) that changes its options or turns
it off there is cleaner than many suppressions.

## Java version problems

**Command line:**

```text
jlint: Java 25 or newer is required, but found Java 21 (/usr/lib/jvm/java-21-openjdk-amd64/bin/java).
jlint: Install Java 25 or point JAVA_HOME at it.
```

Install a JDK 25 and point `JAVA_HOME` at it, at least for the `jlint` command. When you start the jar directly with
an older `java`, the JVM itself complains instead, in less friendly words:

```text
Error: LinkageError occurred while loading main class io.github.stringdotjar.jlint.cli.Main
	java.lang.UnsupportedClassVersionError: io/github/stringdotjar/jlint/cli/Main has been compiled by a more recent version of the Java Runtime (class file version 69.0), this version of the Java Runtime only recognizes class file versions up to 65.0
```

Class file version 69 is Java 25; 65 is Java 21. The cure is the same.

**Gradle, no JDK 25 available:**

```text
Execution failed for task ':jlintMain' (registered by plugin 'io.github.stringdotjar.jlint').
> Error while evaluating property 'javaLauncher' of task ':jlintMain'.
   > Failed to query the value of task ':jlintMain' property 'javaLauncher'.
      > Cannot find a Java installation on your machine (Linux 6.17.0-19-generic amd64) matching: {languageVersion=25, vendor=any vendor, implementation=vendor-specific, nativeImageCapable=false}. Toolchain auto-provisioning is not enabled.
```

The linter runs on Java 25 even when your project's toolchain is older (see [page 1](01-installing.md)). Install a
JDK 25 where Gradle can find it, or enable toolchain auto-provisioning as described in Gradle's
[toolchain documentation](https://docs.gradle.org/current/userguide/toolchains.html).

**Gradle, building a custom rule with an older toolchain:**

```text
> Dependency resolution is looking for a library compatible with JVM runtime version 21, but 'io.github.stringdotjar.jlint:jlint-api:1.0.0' is only compatible with JVM runtime version 25 or newer.
```

The jlint API is built for Java 25, so a rule project needs a Java 25 toolchain.

## LanguageTool does not seem to run

On the command line, `grammar.languagetool.enabled: true` only has an effect when the LanguageTool jars are passed
with `--rules-path`. Without them no grammar findings appear, and `jlint check` prints one note that says so:

```text
jlint: grammar.languagetool.enabled is true, but the languagetool rule is not installed, so no LanguageTool checks ran. ...
```

To check that the jars are found, run `jlint rules --rules-path <folder> | grep languagetool`: if the rule is listed,
the jars are found. In Gradle the plugin adds them by itself. See [page 8](08-docs-and-grammar.md#turning-it-on).

## Still stuck?

`jlint <command> --help` lists every option of a command, and `jlint explain <rule-id>` explains any rule. If that
doesn't help, open an issue at <https://github.com/stringdotjar/jlint/issues>.

---

Previous: [Writing your own rule](10-writing-a-rule.md) | Next: [Handbook home](README.md)
