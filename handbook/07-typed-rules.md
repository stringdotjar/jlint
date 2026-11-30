# 7. Typed rules

Previous: [Per-path overrides](06-overrides.md) | Next: [Documentation and grammar](08-docs-and-grammar.md)

Most jlint rules only look at the *shape* of your code: braces, names, the order of fields, the words in a comment.
That is fast and works on any file that parses, even one whose imports point at libraries jlint has never seen.

A few questions can't be answered from the shape alone. Is `items.getLast()` the method from `java.util.List`, or a
method with the same name on your own class? Is the constructor `new Integer(5)` deprecated? Answering that needs the
compiler to *resolve* every name to the class it refers to, which in turn needs your dependencies.

Think of it like a spellchecker that also knows grammar. A spellchecker sees that "there" is a real word. Only a
grammar checker, which understands how the words of the sentence relate, notices that you meant "their". The typed
tier is jlint's grammar checker: slower, but it sees things the plain checks cannot.

## Which rules are typed?

| Rule | What it needs types for |
|------|-------------------------|
| [`banned-apis`](../docs/rules/banned-apis.md) | Knowing which class a called method really belongs to. |
| [`deprecated-usage`](../docs/rules/deprecated-usage.md) | Knowing whether the thing you call is marked `@Deprecated`. |
| [`link-resolves`](../docs/rules/link-resolves.md) | Checking that `{@link Cart#add}` points at something real. |
| [`nullability-annotations`](../docs/rules/nullability-annotations.md) | Looking at the types of public parameters and return values. |

The [rule reference](../docs/rules/README.md) marks them *typed*. Without typed analysis they are skipped, and jlint
tells you which ones it skipped:

```text
jlint: Typed analysis is off, so these typed rules were skipped: deprecated-usage, link-resolves.
```

That note is not an error. It is there so you never think a rule ran when it did not.

## Turning it on

### Gradle

```kotlin
jlint {
  typed = true
}
```

The plugin then hands each lint task the compile class path of its source set, so jlint sees exactly the
dependencies the compiler sees. It also makes the lint tasks depend on compiling the code first, which is why typed
analysis is off by default.

### Command line

The command-line tool doesn't know your dependencies, so you pass them in:

```sh
jlint check --typed                                   # only the JDK and the checked sources
jlint check --classpath libs/payments.jar             # implies --typed
jlint check --classpath "libs/payments.jar:libs/json.jar" --release 21
```

`--classpath` takes a list separated by the platform's path separator (`:` on macOS and Linux, `;` on Windows) and
can be repeated. `--release` sets the Java version to compile against; by default it is the `java:` value of
`jlint.yml`.

Most build tools can print the class path of a project, which you can then paste or pipe into `--classpath`. In a
Gradle project, simply use the plugin's `typed = true` instead.

## What it costs

Typed analysis asks the Java compiler to do most of the work of compiling your code: reading every dependency and
working out the type of every expression. On a large project that makes a typed run noticeably slower than a run
without types. Two more things to know:

- **The cache is less effective.** Without types, each file is cached on its own. With types, a change to one file
  can change what the compiler knows about its neighbors, so every typed result depends on every checked file and
  on the class path.
- **It needs a correct class path.** That is the topic of the next section.

A common setup is to keep `typed = false` for quick local runs and turn it on in CI, for example with
this in the `jlint { }` block:

```kotlin
jlint {
  typed = providers.environmentVariable("CI").map { true }.orElse(false)
}
```

## When the compiler can't resolve something: `jlint/typed-errors`

If a dependency is missing from the class path, the compiler cannot work out some types. jlint does not give up; it
keeps going and tells you where the picture is incomplete:

```text
jlint: The compiler reported 3 errors while attributing the sources, so typed results may be incomplete. First: Payments.java:3: package com.example.payments does not exist; Payments.java:8: cannot find symbol; Payments.java:8: cannot find symbol.
app/src/main/java/com/example/shop/Payments.java:3:8: info [jlint/typed-errors] The compiler could not fully resolve this, so typed rules may be incomplete here: package com.example.payments does not exist
```

These findings are at level `info`, so they never fail the build. They mean "a typed rule might have missed something
on this line", not "your code is wrong". The cure is almost always to add the missing jar to `--classpath`. In
Gradle, where the class path comes from the build itself, they rarely appear.

If you want missing dependencies to fail the build, raise the level like any other rule:

```yaml
rules:
  jlint/typed-errors: error
```

---

Previous: [Per-path overrides](06-overrides.md) | Next: [Documentation and grammar](08-docs-and-grammar.md)
