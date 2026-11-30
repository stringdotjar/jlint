# 6. Per-path overrides

Previous: [Suppressions and baselines](05-suppressions-and-baselines.md) | Next: [Typed rules](07-typed-rules.md)

Not all code in a project deserves the same rules. Production code should be held to a high standard; tests can be
more relaxed about documentation; generated code shouldn't be linted at all; and a module that runs somewhere special
may need rules of its own. `overrides:` lets one `jlint.yml` express all of that.

## How an override works

An override is a list of path patterns plus a `rules:` section written exactly like the top-level one:

```yaml
extends:
  - jlint:recommended

overrides:
  - paths: ["src/test/**"]
    rules:
      missing-javadoc: off
```

For each file, jlint takes the top-level settings and then applies every override whose patterns match that file, in
the order they are written. An override only changes what it names, so everything else still comes from the layers
before it. If two overrides both match a file and both set the same rule, the later one wins.

## Path patterns

Patterns are matched against the file's path **relative to the folder that holds `jlint.yml`**, always written with
forward slashes, even on Windows. So for a `jlint.yml` in the project root, the file
`src/main/java/com/example/shop/Cart.java` is matched against that exact string.

| Pattern | Matches |
|---------|---------|
| `*` | Anything within one folder name or file name. |
| `**` | Anything across folders. `**/` also matches no folder at all. |
| `?` | One character other than `/`. |
| `{a,b}` | Either `a` or `b`. |
| `[abc]` | One of the listed characters. |

Some examples:

| Pattern | Matches |
|---------|---------|
| `src/test/**` | Everything under `src/test`. |
| `**/src/test/**` | Everything under any `src/test`, in any module. |
| `**/*Test.java` | Every file whose name ends in `Test.java`, anywhere. |
| `Cart.java` | Only a `Cart.java` right next to `jlint.yml`. There is no implicit "anywhere". |
| `**/{model,dto}/**` | Everything in any folder named `model` or `dto`. |

Always quote patterns in YAML (`"**/generated/**"`), because a plain value that starts with `*`, `[` or `{` means
something else to YAML. The full syntax is in the [configuration reference](../docs/configuration.md#path-patterns).

## Example: stricter production code, relaxed tests

```yaml
extends:
  - jlint:recommended

overrides:
  # Production code: no excuses.
  - paths: ["**/src/main/**"]
    rules:
      need-braces: error
      no-star-imports: error
      missing-javadoc:
        level: error
        scope: public

  # Tests: method names like returns_zero_for_an_empty_cart are fine, and test methods need no Javadoc.
  - paths: ["**/src/test/**"]
    rules:
      naming: off
      missing-javadoc: off

exclude:
  - "**/build/**"
  - "**/generated/**"
```

`exclude:` is the stronger tool: matching files are never linted at all, even when you name them on the command line.

## Example: a module that runs on an older Java runtime

Say the shop has two modules. `server/` runs on the newest Java, but `legacy-client/` is shipped to machines that
only have a Java 17 runtime. Code in `legacy-client/` compiles fine against a newer JDK, then crashes at run time with
`NoSuchMethodError` the first time it calls `List.getLast()`, which only exists since Java 21.

The `banned-apis` rule catches this before it ships. Ban the newer APIs only for that module:

```yaml
extends:
  - jlint:recommended

overrides:
  - paths: ["legacy-client/**"]
    rules:
      banned-apis:
        level: error
        apis:
          - java.lang.foreign.**        # a package, including its subpackages
          - java.util.HexFormat         # a type
          - java.util.List#getFirst     # a method: every overload, also through subtypes
          - java.util.List#getLast
          - java.lang.Math#clamp
          - java.lang.StringBuilder#repeat
        message: "'{api}' is newer than Java 17, which this module runs on."
```

The `apis` entries can name a whole package (`java.lang.foreign`, or `java.lang.foreign.**` to include subpackages),
a type, a method or field (`Type#member`), a constructor (`Type#<init>`), or one overload
(`java.lang.String#repeat(int)`). Because the rule resolves what the compiler sees, `java.util.List#getLast` also
catches calls on an `ArrayList` variable.

With that, code in `legacy-client/` gets:

```text
legacy-client/src/main/java/com/example/shop/legacy/Basket.java:17:18: error [banned-apis] 'java.util.List#getLast' is newer than Java 17, which this module runs on.
legacy-client/src/main/java/com/example/shop/legacy/Basket.java:27:17: error [banned-apis] 'java.lang.Math#clamp' is newer than Java 17, which this module runs on.
```

while the same call in `server/` passes. `banned-apis` is a *typed* rule, so it needs typed analysis turned on;
[the next page](07-typed-rules.md) explains what that means. The full option list is on the
[`banned-apis` page](../docs/rules/banned-apis.md).

### In a multi-project Gradle build

Put one `jlint.yml` in the root project. The plugin finds it from every subproject, and paths are still relative to
the root, so `legacy-client/**` means the `legacy-client` subproject. The plugin looks for `jlint.yml` in the root
project first and only then in the project itself, so a per-project file is used only when the root has none. To
point a project at another file, set `configFile` in its `jlint { }` block.

---

Previous: [Suppressions and baselines](05-suppressions-and-baselines.md) | Next: [Typed rules](07-typed-rules.md)
