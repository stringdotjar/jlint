# 10. Writing your own rule

Previous: [Performance rules](09-performance-rules.md) | Next: [Troubleshooting](11-troubleshooting.md)

Every team has conventions no general-purpose linter knows about. When a code review comment keeps coming up ("please
use `isEmpty()` here"), it is a good candidate for a rule: the machine never gets tired of pointing it out, and
reviewers can talk about design instead.

jlint's built-in rules use the same public API as yours, so a custom rule can do anything a built-in one can: report
findings, offer fixes, take options, and show up in `jlint explain`, the JSON Schema and the reports.

On this page we build `shop/prefer-is-empty`, which reports `items.size() == 0` and fixes it to `items.isEmpty()`.

## The moving parts

| Piece | Role |
|-------|------|
| `Rule` | The rule itself. It describes itself with `meta()` and starts a check for each file. |
| `RuleMeta` | The label on the box: id, summary, description, options and examples. Configuration checks, `jlint explain` and the schema all read it. |
| `FileCheck` | The work for one file. jlint walks each syntax tree once and calls `enter(...)` for the node kinds the check asks for. |
| `RuleContext` | Everything the check may read about the file (source, tree, comments, options), and `report(...)` to add a finding. |
| `Fix` | An optional correction attached to a finding, made of text edits. |
| `RuleProvider` | The entry point jlint finds through Java's `ServiceLoader`. It hands over your rules. |

One design point is worth understanding before you write code: a `Rule` is a *recipe*, and each `FileCheck` is *one
cook following it in their own kitchen*. jlint checks several files at the same time with the same rule object, so
the rule must not keep any state in its fields. Anything that belongs to one file lives in the `FileCheck`, which
`start(...)` creates fresh for every file.

## The project

The rule lives in its own small Gradle project and ships as a jar:

```text
shop-jlint-rules/
  settings.gradle.kts
  build.gradle.kts
  src/main/java/com/example/shop/lint/ShopRules.java
  src/main/java/com/example/shop/lint/PreferIsEmpty.java
  src/main/resources/META-INF/services/io.github.stringdotjar.jlint.api.RuleProvider
  src/test/java/com/example/shop/lint/PreferIsEmptyTest.java
```

`settings.gradle.kts`:

```kotlin
rootProject.name = "shop-jlint-rules"
```

`build.gradle.kts`:

```kotlin
plugins {
  `java-library`
  `maven-publish`
}

group = "com.example.shop"
version = "1.0.0"

repositories {
  mavenCentral()
}

java {
  toolchain {
    languageVersion = JavaLanguageVersion.of(25)
  }
}

dependencies {
  // The rule API. The linter brings its own copy at run time, so it stays out of the published jar's dependencies.
  compileOnly("io.github.stringdotjar.jlint:jlint-api:1.0.0")

  // The engine and the configuration loader, to run the rule on real code in tests.
  testImplementation("io.github.stringdotjar.jlint:jlint-engine:1.0.0")
  testImplementation("io.github.stringdotjar.jlint:jlint-config:1.0.0")
  testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
  testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
  useJUnitPlatform()
}

publishing {
  publications {
    create<MavenPublication>("rules") {
      from(components["java"])
    }
  }
}
```

A few things to notice:

- **Java 25.** The jlint API is compiled for Java 25, so the rule project needs a Java 25 toolchain too.
- **`compileOnly` for the API.** jlint already brings `jlint-api` when it loads your jar, so it must not end up a
  second time in your rule's dependencies.
- **The engine in tests.** `jlint-engine` and `jlint-config` let the tests run the rule on real code exactly as jlint
  does.
- **`maven-publish`**, so the rule jar can be published like any other library. For trying it out on your own
  machine, `./gradlew publishToMavenLocal` puts it into your local Maven repository, and adding `mavenLocal()` to
  `repositories` lets other builds find it there.

## The provider

The provider is the front door. jlint loads every `RuleProvider` it finds and asks it for its rules:

```java
package com.example.shop.lint;

import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleProvider;
import java.util.List;

/** The custom jlint rules of the shop. */
public final class ShopRules implements RuleProvider {

  @Override
  public String id() {
    return "shop";
  }

  @Override
  public List<Rule> rules() {
    return List.of(new PreferIsEmpty());
  }
}
```

For `ServiceLoader` to find it, the jar needs a file named
`META-INF/services/io.github.stringdotjar.jlint.api.RuleProvider` that contains the provider's class name:

```text
com.example.shop.lint.ShopRules
```

## The rule

```java
package com.example.shop.lint;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.TextEdit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.SourceVersion;

/** Reports size() == 0 and similar comparisons that read better as isEmpty(). */
public final class PreferIsEmpty implements Rule {

  private static final RuleMeta META = RuleMeta.builder("shop/prefer-is-empty")
      .category(Category.STYLE)
      .summary("Use isEmpty() instead of comparing a size with zero.")
      .description("""
          Comparing size() or length() with zero says how big something is when the question is whether it \
          is empty. The rule reports x.size() == 0 and x.size() != 0 (and the same for every method in the \
          methods option) and offers a fix that rewrites them to x.isEmpty() and !x.isEmpty().

          The rule only reads the syntax tree, so it trusts that a type with a size() method also has isEmpty().""")
      .option(OptionSpec.stringList("methods", List.of("size", "length"),
          "Names of the methods whose comparison with zero is reported."))
      .option(OptionSpec.bool("check-not-equal", true,
          "Whether x.size() != 0 is reported too, not only x.size() == 0."))
      .example(CodeExample.good("boolean empty(java.util.List<String> items) { return items.isEmpty(); }"))
      .example(CodeExample.bad("boolean empty(java.util.List<String> items) { return items.size() == 0; }",
          "The fix rewrites the comparison to items.isEmpty()."))
      .example(CodeExample.good("boolean any(java.util.List<String> items) { return items.size() != 0; }",
          "Allowed when check-not-equal is off.").with(Map.of("check-not-equal", false)))
      .fixable()
      .build();

  /** Creates the rule; the rule provider calls this. */
  public PreferIsEmpty() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public List<OptionProblem> validate(RuleOptions options) {
    List<OptionProblem> problems = new ArrayList<>();
    for (String name : options.stringList("methods")) {
      if (!SourceVersion.isIdentifier(name)) {
        problems.add(new OptionProblem("methods", "'" + name + "' is not a method name."));
      }
    }
    return problems;
  }

  @Override
  public FileCheck start(RuleContext context) {
    List<String> methods = context.options().stringList("methods");
    boolean notEqual = context.options().bool("check-not-equal");
    return new FileCheck() {
      @Override
      public Set<Tree.Kind> kinds() {
        return notEqual ? EnumSet.of(Tree.Kind.EQUAL_TO, Tree.Kind.NOT_EQUAL_TO) : EnumSet.of(Tree.Kind.EQUAL_TO);
      }

      @Override
      public void enter(TreePath path) {
        BinaryTree comparison = (BinaryTree) path.getLeaf();
        ExpressionTree receiver = receiver(comparison.getLeftOperand(), comparison.getRightOperand());
        if (receiver == null) {
          receiver = receiver(comparison.getRightOperand(), comparison.getLeftOperand());
        }
        if (receiver == null) {
          return;
        }
        String target = context.source().substring(context.startOf(receiver), context.endOf(receiver));
        boolean empty = comparison.getKind() == Tree.Kind.EQUAL_TO;
        String replacement = (empty ? "" : "!") + target + ".isEmpty()";
        Fix fix = Fix.of("Use " + replacement + ".",
            TextEdit.replace(context.startOf(comparison), context.endOf(comparison), replacement));
        context.report("Use " + replacement + " instead of comparing with zero.", comparison, fix);
      }

      /** Returns the receiver of call if it is x.size() and zero is the literal 0, else null. */
      private ExpressionTree receiver(ExpressionTree call, ExpressionTree zero) {
        if (!(zero instanceof LiteralTree literal) || !Integer.valueOf(0).equals(literal.getValue())) {
          return null;
        }
        if (!(call instanceof MethodInvocationTree invocation) || !invocation.getArguments().isEmpty()) {
          return null;
        }
        if (!(invocation.getMethodSelect() instanceof MemberSelectTree select)) {
          return null;
        }
        return methods.contains(select.getIdentifier().toString()) ? select.getExpression() : null;
      }
    };
  }
}
```

Let's walk through it.

**The metadata (`META`).** It is created once and kept in a `static final` field.

- The id `shop/prefer-is-empty` is kebab-case with a `shop/` namespace in front. Third-party rules always use a
  namespace, so they can never clash with a built-in rule.
- The summary is one sentence on one line, ending with a period. `RuleMeta` refuses anything else.
- Each `OptionSpec` declares an option with its type, default and description. jlint uses them to check
  `jlint.yml` (a misspelled option or a number where a list belongs is a configuration error), to build the schema
  for editor completion, and to fill in defaults. The name `level` is reserved.
- The `CodeExample`s show what the rule accepts and reports. `jlint explain` prints them, and `.with(...)` ties an
  example to option values.
- `.fixable()` tells users that some findings come with a fix.

The builder defaults to the syntax tier (no type information needed) and to `warn` as the level in the
`jlint:recommended` preset. Call `.level(Level.OFF)` for a rule that users should turn on deliberately, and
`.tier(Tier.TYPED)` for a rule that needs types (see [page 7](07-typed-rules.md)).

**`validate(...)`** runs when `jlint.yml` loads. Option *types* are already checked from the `OptionSpec`s; this
method checks what types can't express, such as "every entry must be a method name". Each `OptionProblem` becomes a
configuration error at the line of that option, so a mistake shows up before any file is checked:

```text
Invalid jlint configuration:
  /home/me/shop/jlint.yml:7:14: 'size()' is not a method name.
```

**`start(...)`** is called once per file. It reads the options and returns a `FileCheck`. Its `kinds()` asks the
shared tree walk for `==` and `!=` nodes only, and `enter(...)` is called for each of them. The tree types
(`BinaryTree`, `MethodInvocationTree`, ...) come from the JDK's `com.sun.source.tree` package, the public API of the
Java compiler.

**The finding and its fix.** `context.report(message, tree, fix)` reports at the position of the node. The `Fix`
holds one `TextEdit` that replaces the whole comparison. Edit offsets always refer to the original source, and the
rule never picks its own level: jlint applies whatever `jlint.yml` configures.

One rule of thumb: never throw an exception to signal a finding. An exception means the rule has a bug; jlint reports
it as `jlint/rule-crash` and stops calling the rule for that file.

## Testing the rule

The test runs the real engine on a small file in a temporary folder:

```java
package com.example.shop.lint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import io.github.stringdotjar.jlint.config.JlintConfig;
import io.github.stringdotjar.jlint.engine.LintRequest;
import io.github.stringdotjar.jlint.engine.Linter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PreferIsEmptyTest {

  private static final RuleRegistry REGISTRY = RuleRegistry.of(List.of(new ShopRules()));

  @TempDir
  Path dir;

  @Test
  void reportsSizeComparedWithZeroAndFixesIt() throws Exception {
    List<Finding> findings = lint("shop/prefer-is-empty: warn", """
        class Cart {
          boolean empty(java.util.List<String> items) {
            return items.size() == 0;
          }
        }
        """);
    assertEquals(1, findings.size());
    Finding finding = findings.get(0);
    assertEquals("Use items.isEmpty() instead of comparing with zero.", finding.message());
    String source = Files.readString(dir.resolve("Cart.java"));
    assertTrue(finding.fix().apply(source).contains("return items.isEmpty();"));
  }

  @Test
  void zeroOnTheLeftAndNotEqualAreReported() throws Exception {
    List<Finding> findings = lint("shop/prefer-is-empty: warn", """
        class Cart {
          boolean any(String name) {
            return 0 != name.length();
          }
        }
        """);
    assertEquals("Use !name.isEmpty() instead of comparing with zero.", findings.get(0).message());
  }

  @Test
  void notEqualCanBeAllowed() throws Exception {
    List<Finding> findings = lint("""
        shop/prefer-is-empty:
            level: warn
            check-not-equal: false""", """
        class Cart {
          boolean any(java.util.List<String> items) {
            return items.size() != 0;
          }
        }
        """);
    assertTrue(findings.isEmpty());
  }

  @Test
  void rejectsAMethodNameThatIsNotAnIdentifier() {
    ConfigException error = assertThrows(ConfigException.class, () -> config("""
        shop/prefer-is-empty:
            level: warn
            methods: ["size()"]"""));
    assertTrue(error.getMessage().contains("'size()' is not a method name."), error.getMessage());
  }

  private List<Finding> lint(String rule, String code) throws Exception {
    Path file = dir.resolve("Cart.java");
    Files.writeString(file, code);
    Linter linter = new Linter(REGISTRY, config(rule));
    return linter.lint(LintRequest.builder().baseDirectory(dir).file(file).build()).findings();
  }

  private JlintConfig config(String rule) throws ConfigException {
    String yaml = "extends: []\nrules:\n  " + rule + "\n";
    return new ConfigLoader(REGISTRY).parse(yaml, dir, "jlint.yml");
  }
}
```

`RuleRegistry.of(...)` builds a registry with only your provider, `ConfigLoader.parse(...)` reads a configuration from
a string, and `Linter.lint(...)` runs it. `extends: []` keeps the built-in presets out, so the test sees only your
rule. Test what the rule's documentation promises: the bad case, the good case, every option, and the configuration
errors from `validate`.

```sh
./gradlew build
```

compiles the rule, runs the tests and writes `build/libs/shop-jlint-rules-1.0.0.jar`.

## Using the rule from Gradle

Add the jar to the `jlint` configuration of the project you want to lint. With the published coordinates:

```kotlin
dependencies {
  jlint("com.example.shop:shop-jlint-rules:1.0.0")
}
```

Or straight from a file:

```kotlin
dependencies {
  jlint(files("libs/shop-jlint-rules-1.0.0.jar"))
}
```

Then configure it in `jlint.yml` like any other rule:

```yaml
extends:
  - jlint:recommended

rules:
  shop/prefer-is-empty: error
```

`./gradlew jlintCheck` now reports it, and `./gradlew jlintFix` applies its fix:

```text
src/main/java/com/example/shop/Basket.java:16:12: error [shop/prefer-is-empty] Use items.isEmpty() instead of comparing with zero.
```

## Using the rule from the command line

Pass the jar, or a folder of jars, with `--rules-path`:

```sh
jlint check --rules-path libs/
jlint explain shop/prefer-is-empty --rules-path libs/
jlint schema --rules-path libs/ --output jlint.schema.json   # editor completion for your rule's options
```

Every command that reads `jlint.yml` needs the `--rules-path` once the file mentions your rule. Without it, jlint
doesn't know the rule and says so:

```text
Invalid jlint configuration:
  /home/me/shop/jlint.yml:5:3: Unknown rule 'shop/prefer-is-empty'.
```

## Going further

- `RuleContext` also gives you every comment (`comments()`), the prose of comments with an exact map back to the
  source (`prose()`), and the raw source text (`source()`). Text-only rules can do all of their work in
  `FileCheck.finish()`.
- A typed rule (`.tier(Tier.TYPED)`) can use `context.trees()`, `elements()` and `types()` to resolve symbols.
- `context.settings()` holds the project-wide settings from `jlint.yml`, such as the Java release and the
  documentation style.
- For a remark about the whole run rather than one place in a file, such as an option entry that can never match,
  call `context.note(...)`. Notes are printed once each, prefixed with `jlint:`, and never fail the run.
- A rule set can ship its own preset levels as resources named `jlint/presets/recommended.yml` or
  `jlint/presets/strict.yml`; jlint merges them into the built-in presets.
- The Javadoc of `Rule`, `FileCheck` and `RuleContext` in `jlint-api` covers every detail.

---

Previous: [Performance rules](09-performance-rules.md) | Next: [Troubleshooting](11-troubleshooting.md)
