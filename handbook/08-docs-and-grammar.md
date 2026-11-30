# 8. Documentation and grammar

Previous: [Typed rules](07-typed-rules.md) | Next: [Performance rules](09-performance-rules.md)

Documentation comments are the user interface of your code: they are what people read in their IDE before they call
a method. Typos and half-finished sentences there make an API look careless, and missing `@param` tags leave readers
guessing. jlint treats comments as text worth checking, with a whole family of rules for them.

## Two styles of documentation comments

Since Java 23, documentation comments can be written in Markdown, with `///` at the start of each line, next to the
classic `/** ... */` comments with HTML:

```java
/**
 * Runs the checkout for one <b>basket</b>.
 *
 * <p>The checkout is the last step before payment.
 */
public final class Checkout {}
```

```java
/// Runs the checkout for one **basket**.
///
/// The checkout is the last step before payment.
public final class Checkout {}
```

jlint understands both. Every documentation rule (`missing-javadoc`, `doc-tags`, `summary-sentence`, the spelling
rules and the rest) works the same on either style.

## Picking one style: `doc-style`

Mixing the two styles in one code base is harder to read. Tell jlint which one your project uses with `docs.style`,
and turn on the `doc-style` rule, which the presets leave off:

```yaml
extends:
  - jlint:recommended

java: 25

docs:
  style: markdown     # or classic; the default, either, accepts both

rules:
  doc-style: warn
```

Now every classic comment is reported, and in most cases the finding comes with a fix that converts it:

```diff
-/**
- * Runs the checkout for one <b>basket</b>.
- *
- * <p>The checkout is the last step before payment.
- */
+/// Runs the checkout for one **basket**.
+///
+/// The checkout is the last step before payment.
 public final class Checkout {
```

So converting a whole project is one `jlint fix` (preview it with `--dry-run` first, as always). It works in the
other direction too, with `style: classic`. When a comment contains something that has no equivalent in the other
style, jlint leaves it alone and the message explains why. Markdown is never required when `java:` is below 23,
because older compilers don't understand `///` comments.

## Rules for prose

These rules read the *text* of your comments. The ones the `jlint:recommended` preset turns on:

| Rule | Checks |
|------|--------|
| [`summary-sentence`](../docs/rules/summary-sentence.md) | A doc comment starts with one summary sentence that ends with a period. |
| [`doc-tags`](../docs/rules/doc-tags.md) | Every parameter, return value and thrown exception is documented. |
| [`non-empty-tags`](../docs/rules/non-empty-tags.md) | `@param x` is followed by a description. |
| [`ascii-prose`](../docs/rules/ascii-prose.md) | Comments use plain ASCII characters. |
| [`sentence-case`](../docs/rules/sentence-case.md), [`sentence-end`](../docs/rules/sentence-end.md) | Sentences start with a capital letter and end with punctuation. |
| [`repeated-word`](../docs/rules/repeated-word.md) | "the the". |
| [`article-agreement`](../docs/rules/article-agreement.md) | "a" versus "an" ("an hour", "a unit"). |
| [`spelling-locale`](../docs/rules/spelling-locale.md) | One variety of English ("behavior" versus "behaviour"), from `docs.language`. |
| [`spelling`](../docs/rules/spelling.md) | Spelling, against an American English dictionary. |

All of them skip code: `{@code ...}`, backticks, `<pre>` blocks and license headers are never checked. See the
[rule reference](../docs/rules/README.md#documentation) for the full list.

## Spelling and your own words

The `spelling` rule knows about 164,000 English words and a list of programming terms. It never reports names
declared or used in the same file, URLs, numbers, all-capital acronyms, or capitalized words it doesn't know (those
are probably names, like your product's). It does not know your team's lowercase jargon, though:

```text
src/main/java/com/example/shop/Catalog.java:6:17: warn [spelling] Possible misspelling: 'skus'. Did you mean 'skis', 'skua' or 'sous'?
```

Teach it new words with `grammar.words`. Every spelling and grammar rule reads this list, and lists from every
layer (presets, extended files) add up:

```yaml
grammar:
  words:
    - skus        # the plural of SKU, as written in our comments
    - upsell
```

The `spelling` rule also has its own `words` option, for words only that rule should accept. Only `en-US` is
supported for spelling today; with any other `docs.language` the `spelling` rule does nothing.

## LanguageTool: a full grammar checker

The built-in grammar rules are fast and careful, but they only catch simple mistakes. For real grammar checking,
jlint can use [LanguageTool](https://languagetool.org), a full open source grammar checker. It finds mistakes like
"This methods returns nothing":

```text
src/main/java/com/example/shop/Receipt.java:9:9: warn [languagetool] The singular determiner 'this' may not agree with the plural noun 'methods'. Did you mean these? (THIS_NNS) Suggestions: These.
```

It is optional because it is heavy. Measured with LanguageTool 6.8 on a slow machine:

| Cost | Value |
|------|-------|
| Download | about 68 MB of jars |
| Start up | about 3.6 seconds for the first check in a run, while LanguageTool loads |
| Each further comment | a few tens of milliseconds |
| Memory | about 210 MB of heap |

Results are cached, so unchanged files are not checked again on the next run.

### Turning it on

Switch it on in `jlint.yml`:

```yaml
grammar:
  languagetool:
    enabled: true
```

**Gradle:** that's all. The plugin reads `jlint.yml`, sees the switch, and downloads LanguageTool by itself.

**Command line:** the command-line tool doesn't include LanguageTool, so you pass its jars with `--rules-path`. One
way to download them is a tiny Gradle build in an empty folder:

```kotlin
// build.gradle.kts
plugins {
  java
}

repositories {
  mavenCentral()
}

val languageTool by configurations.creating

dependencies {
  languageTool("io.github.stringdotjar.jlint:jlint-languagetool:1.0.0")
}

tasks.register<Sync>("languageToolJars") {
  from(languageTool)
  into(layout.projectDirectory.dir("jlint-languagetool"))
}
```

Run `gradle languageToolJars`, then point jlint at the folder:

```sh
jlint check --rules-path path/to/jlint-languagetool
```

LanguageTool writes its log messages through SLF4J, a small logging facade that needs a backend. The
`jlint-languagetool` jar brings `slf4j-nop`, a backend that discards the messages, so a run stays quiet and you
don't see `SLF4J(W): No SLF4J providers were found.` lines. The `Sync` task above copies it into the folder together
with the other jars. If you choose the jars by hand, include `slf4j-nop` as well.

If a LanguageTool check doesn't suit your comments, copy its id from the message (such as `THIS_NNS`) into the
`disabled-rules` option of the [`languagetool` rule](../docs/rules/languagetool.md).

---

Previous: [Typed rules](07-typed-rules.md) | Next: [Performance rules](09-performance-rules.md)
