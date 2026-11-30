# 4. Fixing findings automatically

Previous: [Running checks and reading reports](03-running.md) | Next: [Suppressions and baselines](05-suppressions-and-baselines.md)

Some findings have exactly one sensible correction. A lowercase `l` after a long literal should be an uppercase `L`;
the word "the the" should be "the". Making you type those by hand would be a waste of your time, so many rules attach a
*fix* to their findings, and jlint can apply them for you.

## Preview first, then apply

On the command line:

```sh
jlint fix --dry-run    # show what would change, as a diff; change nothing
jlint fix              # apply the fixes to the files
```

The dry run prints a unified diff, the same format `git diff` uses:

```diff
--- a/src/main/java/com/example/shop/Cart.java
+++ b/src/main/java/com/example/shop/Cart.java
@@ -8,14 +8,14 @@
 public class Cart {
 
   private final List<String> items = new ArrayList<>();
-  long total = 0l;
+  long total = 0L;
 
   public void add(String item) {
-    if (item == null) return;
+    if (item == null) { return; }
     items.add(item);
   }
 
-  /** Returns teh number of items in the the cart. */
+  /** Returns teh number of items in the cart. */
   public int size() {
     return items.size();
   }
jlint: Would apply 3 fixes (0 skipped) in 1 file after 2 passes.
```

Notice that "teh" was *not* changed. The `spelling` rule only suggests words; guessing which word you meant is not
safe enough to do on its own. Findings without a fix stay for you to handle.

`jlint fix --dry-run` exits with status `1` when it would change something, so a CI step can use it to check that
nobody forgot to apply the fixes.

With Gradle:

```sh
./gradlew jlintFix --preview        # print the diff for every source set; change nothing
./gradlew jlintFixMain --preview    # the same for the main sources only
./gradlew jlintFix                  # apply the fixes to every source set
```

Gradle reserves `--dry-run` (and `-m`) for its own purpose, which is to list the tasks a build would run without
running them, and it handles that option before any task sees it. That is why the plugin's option is called
`--preview` and the command-line tool's is `--dry-run`. Both `jlintFix` and the per-source-set tasks
(`jlintFixMain`, `jlintFixTest`, ...) accept `--preview`; the aggregate task passes it on to every source set.

## Why fixes run in passes

One fix can make another one possible. For example, after braces are added around an `if` body, a different rule
might have something to say about the new block. So jlint applies all fixes that don't overlap, checks the files
again, and repeats until nothing is left to fix, at most ten times by default. That is what "after 2 passes" means in
the output above. Change the limit with `jlint fix --passes 5`, or with `fixPasses = 5` in the Gradle `jlint { }`
block.

## Which rules can fix their findings?

The **Fix** column of the [rule reference](../docs/rules/README.md) tells you. Among the fixable rules are
`need-braces`, `upper-ell`, `modifier-order`, `redundant-modifier`, `field-layout`, `doc-style`, `repeated-word` and
`article-agreement`. Some rules only fix *some* of their findings, when they can be sure; the rule's page explains
when.

## Staying safe

Fixes are designed to be safe: they change how the code looks, not what it does. Still, a tool editing your files
deserves a little care:

1. **Commit or stash first.** Then `git diff` shows exactly what jlint changed, and `git checkout .` undoes it.
2. **Preview on a large code base.** The first `jlint fix` on an old project can touch hundreds of files. A dry run
   tells you what you're in for.
3. **Re-run your tests.** It costs a minute and catches the unexpected.
4. **Run your formatter afterwards.** jlint keeps edits small and doesn't reformat; the `need-braces` fix above
   writes `{ return; }` on one line, which your formatter may want to spread out.

`field-layout` deserves a special mention. It reorders fields, and field initializers run in the order the fields are
written. Moving `long createdAt = System.nanoTime();` above a field whose initializer calls a method could change
what the program does. So the rule is deliberately conservative: when initializers might depend on each other, it
reports the finding but offers no fix, and tells you why:

```text
src/main/java/com/example/shop/Order.java:6:3: warn [field-layout] Field 'createdAt' should come before field 'log'. No fix is offered, because the initializers of 'log' and 'createdAt' may depend on each other (a method call, an object creation or a non-constant field), so their order must stay.
```

In that case, decide for yourself whether moving the field is safe, and move it by hand (or suppress the finding, as
shown on the next page).

---

Previous: [Running checks and reading reports](03-running.md) | Next: [Suppressions and baselines](05-suppressions-and-baselines.md)
