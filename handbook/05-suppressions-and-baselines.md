# 5. Suppressions and baselines

Previous: [Fixing findings automatically](04-fixing.md) | Next: [Per-path overrides](06-overrides.md)

No rule is right every single time, and no team can fix ten thousand old findings in one afternoon. jlint has a tool
for each situation:

- A **suppression** silences one finding in one place, with a written reason. Use it when the rule is wrong *here*.
- A **baseline** remembers every finding a project already has, so only *new* ones fail the build. Use it when
  adopting jlint (or a stricter rule) on an existing code base.

## Suppressing one spot

### With a comment

Write `// jlint:ignore <rule-id> -- <reason>`:

```java
public static long withTax(long cents) {
  // jlint:ignore need-braces -- a guard clause reads better on one line
  if (cents <= 0) return 0;
  return cents + tax(cents);
}
```

Where you put the comment decides what it covers:

- On a line of its own, it covers the **next line of code**.
- At the end of a line of code, it covers **that line**:

  ```java
  long tax = (long) (cents * TAX), rounded = tax; // jlint:ignore one-var-per-declaration -- kept for a smaller diff
  ```

Name several rules with commas (`// jlint:ignore naming, need-braces -- ...`), or `all` for every rule. Only `//`
comments count; a `/* */` comment is never a suppression.

**The reason is required.** It is the note your future self and your reviewers will read when they wonder why the
rule was silenced. A suppression without one still works, but jlint warns about it:

```text
src/main/java/com/example/shop/Prices.java:34:3: warn [jlint/suppression] A jlint:ignore comment needs a reason: write '// jlint:ignore need-braces -- <why>'.
```

### With an annotation

To silence a rule for a whole class, method, field or variable, use the standard `@SuppressWarnings` annotation with
a `jlint:` prefix:

```java
@SuppressWarnings("jlint:naming")
static int Legacy_Total() {
  return 0;
}

@SuppressWarnings({"jlint:all", "unchecked"})
class GeneratedPrices {}
```

Strings without the `jlint:` prefix, like `"unchecked"`, are left to the compiler as usual. The annotation form
needs no reason, because it is a normal Java annotation that reviewers already know how to read.

### Suppressions that suppress nothing

Code changes. A suppression that was needed last year may hide nothing today, and then it is just noise that makes
readers wonder what is wrong with the line. jlint reports those:

```text
src/main/java/com/example/shop/Prices.java:29:3: warn [jlint/unused-suppression] The suppression of 'upper-ell' did not match any finding; remove it.
```

Delete the comment (or the annotation entry) and the warning goes away. A suppression for a rule that did not run on
the file, for example because it is turned off there, is never reported as unused.

Parse errors and the other findings of jlint's own `jlint/...` rules cannot be suppressed.

## Baselines: adopting jlint on an existing code base

Imagine turning on jlint in a five-year-old project and getting 4,000 findings. Fixing them all first would block
everyone for weeks, and turning rules off would let new problems in. A baseline is the middle path. It works like
*grandfathering* in a new building code: existing houses don't have to be rebuilt the day the rule passes, but every
new house must follow it, and an old house that gets renovated must be brought up to the code.

### 1. Record the current findings

```sh
jlint baseline           # command line
./gradlew jlintBaseline  # Gradle: records every source set into the one file
```

Both write `jlint-baseline.yml` next to `jlint.yml`. The result is a readable YAML file:

```text
version: 1
entries:
  - file: "src/main/java/com/example/shop/Cart.java"
    rule: "missing-javadoc"
    message: "Missing documentation comment for public method 'add'."
    hash: "64c5432b1917cd32"
```

Commit it next to `jlint.yml`.

### 2. Lint as usual

From now on, `jlint check` and `./gradlew jlintCheck` hide every finding that is in the baseline and report only the
new ones. Both find the file by itself, because it sits next to `jlint.yml`, and they tell you so:

```text
jlint: Using the baseline file /home/me/shop/jlint-baseline.yml, because it sits next to the configuration. ...
```

A clean run simply says `No problems found.`

### Choosing another file, or turning the baseline off

To keep the baseline somewhere else, name it in `jlint.yml`. The path is relative to `jlint.yml`, and both the
command line and the Gradle plugin use it for recording and for checking:

```yaml
baseline: config/jlint-baseline.yml
```

To pick a file for one run instead, the command line has options: `jlint baseline --output <file>` records into
another file, and `jlint check --baseline <file>` (or `jlint fix --baseline <file>`) reads it. In Gradle, set the
`baseline` property of the `jlint { }` block; it wins over the `baseline:` entry of `jlint.yml` for recording and for
checking:

```kotlin
jlint {
  baseline = layout.projectDirectory.file("config/jlint-baseline.yml")
}
```

To see every finding once, ignore the baseline: `jlint check --no-baseline` on the command line, or
`useBaseline = false` in the `jlint { }` block of Gradle.

### In a multi-project Gradle build

One baseline file serves the whole build. Keep `jlint.yml` and `jlint-baseline.yml` in the root project and run:

```sh
./gradlew jlintBaseline
```

Every subproject records its findings into the same file. A subproject replaces only the entries of its own files and
leaves the rest alone, like each team updating its own section of a shared notice board. Entries carry the path from
the root project (`server/src/main/java/...`), so subprojects never collide, and the result is the same whatever
order the subprojects run in. Subprojects may run in parallel: the file is locked while it is updated, so they take
turns instead of overwriting each other.

Running one subproject, as in `./gradlew :server:jlintBaseline`, refreshes only that subproject's entries. Entries of
files that were deleted are dropped the next time any subproject records.

### How findings are matched

Each entry stores the file, the rule, the message and a hash of the offending line, but *not* the line number. So
adding code above an old finding, or re-indenting its line, keeps it matched. Changing the line itself makes the
finding count as new: you touched that code, so you get to clean it up. That is the renovation part of the building
code.

### Shrinking the baseline over time

A baseline is a to-do list, not a permanent excuse. To shrink it:

1. See everything, including the baselined findings:

   ```sh
   jlint check --no-baseline
   ```

2. Fix a batch, for example one rule or one package at a time. `jlint fix` handles the fixable ones in seconds.
3. Record the baseline again (`jlint baseline` or `./gradlew jlintBaseline`), so the fixed entries disappear. The
   command line replaces the whole file; Gradle refreshes the entries of the files it checked.
4. Commit the smaller file. Its size in the diff is a nice measure of progress.

Record the baseline again *only* after fixing things, never to make a failing build pass: re-recording also accepts
any new findings that slipped in.

---

Previous: [Fixing findings automatically](04-fixing.md) | Next: [Per-path overrides](06-overrides.md)
