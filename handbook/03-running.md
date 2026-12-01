# 3. Running checks and reading reports

Previous: [Your first configuration](02-first-config.md) | Next: [Fixing findings automatically](04-fixing.md)

A linter is only useful if it runs often: on your machine before you commit, and in CI on every pull request. This
page shows how to run jlint in both places and how to read what it tells you.

## With Gradle

The plugin adds one lint task per source set, plus one task that runs them all:

| Task | What it lints |
|------|---------------|
| `jlintMain` | `src/main/java` |
| `jlintTest` | `src/test/java` |
| `jlintCheck` | Every source set |

Other source sets get their own task the same way (a source set named `integration` gets `jlintIntegration`).
`./gradlew check`, and so `./gradlew build`, depends on `jlintCheck`, so the lint runs with your tests without any
extra setup.

```sh
./gradlew jlintCheck    # lint everything
./gradlew jlintMain     # lint only the main sources
```

The `jlint { }` block controls how strict the build is:

```kotlin
jlint {
  maxWarnings = 10        // more than 10 warnings fail the build
  ignoreFailures = false  // true reports findings but never fails the build
}
```

Without `maxWarnings`, any number of warnings passes and only errors fail the build.

## With the command line

```sh
jlint check                  # lint every .java file under the current folder
jlint check src/main/java    # lint one folder (or several, or single files)
jlint check --changed        # only the files git reports as modified, added or new
jlint check --rule naming    # run one rule; its configured options still apply
jlint check --max-warnings 10
```

`jlint check --help` lists every option. `--changed` is great in a pre-commit hook, because it only looks at what you
touched.

A few options work with every command, before or after the command word:

| Option | What it does |
|--------|--------------|
| `--config <file>` | Use this `jlint.yml` instead of searching for the closest one. |
| `--base-dir <dir>` | Start from another folder: paths, reports and the search for `jlint.yml` begin there. |
| `--rules-path <jars>` | Load third-party rule jars (see [page 10](10-writing-a-rule.md)). |
| `--quiet`, `-q` | Print only findings and errors. |
| `--cache-dir <dir>`, `--no-cache` | Move or skip the incremental cache (see [page 11](11-troubleshooting.md)). |

## Reading the output

Each finding is one line:

```text
src/main/java/com/example/shop/Cart.java:14:23: warn [need-braces] The body of 'if' needs braces.
```

From left to right: the file, the line (14) and column (23) where the problem starts, the level, the rule id in
brackets, and the message. Most editors and terminals let you click the `file:line:column` part to jump there. If a
message is not clear, `jlint explain need-braces` tells you what the rule wants and why.

The last line sums up the run:

```text
7 problems (1 error, 6 warnings, 0 infos) in 1 file; 3 can be fixed automatically.
```

"Can be fixed automatically" is your cue for [page 4](04-fixing.md).

You may also see notes that start with `jlint:`, such as:

```text
jlint: Typed analysis is off, so these typed rules were skipped: deprecated-usage, link-resolves.
```

Notes tell you something about the run as a whole. They never fail it. Add `--quiet` (or `-q`) to hide them. The note
above is explained on [page 7](07-typed-rules.md).

## Exit codes

Scripts and CI decide what to do from the exit status of `jlint`:

| Status | Meaning |
|--------|---------|
| `0` | Clean, or only warnings within `--max-warnings`. |
| `1` | At least one error, or more warnings than `--max-warnings` allows. |
| `2` | Something else went wrong: bad arguments, an invalid `jlint.yml`, or an I/O problem such as a report that cannot be written. |

The difference between `1` and `2` matters: `1` means "your code has problems", `2` means "jlint could not do its
job". In Gradle, both make the task fail.

## Report formats

The same findings can be written in four formats:

| Format | Good for |
|--------|----------|
| `console` | People. The default. |
| `json` | Your own scripts and dashboards. |
| `sarif` | Code scanning tools, such as GitHub code scanning (SARIF 2.1.0). |
| `github` | Annotations right on the lines of a GitHub pull request, when run inside GitHub Actions. |

On the command line, `--format` picks what goes to the terminal, and `--report <format>=<file>` writes a file in
addition. You can repeat `--report`:

```sh
jlint check --format json                               # JSON on the terminal instead of text
jlint check --report sarif=build/jlint.sarif            # text on the terminal, SARIF in a file
jlint check --report json=build/jlint.json --report sarif=build/jlint.sarif
```

`--report json=build/jlint.json` is short for `--format json --output build/jlint.json`: an `--output` belongs to
the `--format` just before it. Relative files are resolved against the base folder, and missing folders are created.

In Gradle, turn reports on in the `jlint { }` block:

```kotlin
jlint {
  reports {
    console { required = true }   // on by default
    json { required = true }      // off by default
    sarif { required = true }     // off by default
    github { required = true }    // on by default when GITHUB_ACTIONS=true
  }
}
```

Each lint task writes its files to `build/reports/jlint/`, named after the task: `jlintMain.json`,
`jlintMain.sarif`, `jlintTest.sarif`, and so on. Set `outputLocation` on a report in this block to choose another
folder, for example `sarif { required = true; outputLocation = layout.buildDirectory.dir("sarif") }`. With an
`outputLocation`, even the console and GitHub reports go to a file instead of the build output.

Inside GitHub Actions the `github` report is already on, so findings appear as annotations on the pull request with no
setup at all.

## Code scanning on GitHub

GitHub code scanning collects findings from SARIF files and shows them in the **Security** tab and on pull
requests, where they stay until the code is fixed. Here is a complete workflow for a Gradle project:

```yaml
# .github/workflows/lint.yml
name: Lint

on:
  push:
    branches: [main]
  pull_request:

permissions:
  contents: read
  security-events: write    # needed to upload SARIF

jobs:
  jlint:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v5

      - uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: 25

      - uses: gradle/actions/setup-gradle@v5

      - name: Lint
        run: ./gradlew jlintCheck

      - name: Upload SARIF
        if: always()            # upload the findings even when the lint step failed
        uses: github/codeql-action/upload-sarif@v4
        with:
          sarif_file: build/reports/jlint/jlintMain.sarif
          category: jlint-main
```

It needs `sarif { required = true }` in the `jlint { }` block. The `if: always()` matters: the lint step fails when
it finds errors, which is exactly when you want the upload to happen. To upload the test sources as well, add a second
upload step for `jlintTest.sarif` with another `category`, such as `jlint-test`, so GitHub keeps the two apart.

With the command-line tool, replace the Gradle steps with a step that runs
`jlint check --report sarif=build/jlint.sarif`, and upload `build/jlint.sarif`. One file then covers every path.

---

Previous: [Your first configuration](02-first-config.md) | Next: [Fixing findings automatically](04-fixing.md)
