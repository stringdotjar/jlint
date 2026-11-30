/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FixerTest {

  @TempDir
  Path dir;

  private Linter linter(Rule... rules) {
    RuleRegistry registry = Fx.registry(rules);
    return new Linter(registry, Fx.config(registry, dir, ""));
  }

  @Test
  void conflictingFixesWaitForTheNextPass() throws IOException {
    Path file = Fx.write(dir, "A.java", "class A { String s = \"xxxx\"; }\n");
    FixResult result = linter(Fx.shrink("shrink", "xx", "x")).fix(Fx.request(dir).build(), 10, false);
    assertEquals("class A { String s = \"x\"; }\n", Files.readString(file));
    assertEquals(3, result.applied());
    assertEquals(0, result.skipped());
    assertEquals(3, result.passes());
    assertEquals(List.of(file), result.changedFiles());
    assertTrue(result.remaining().findings().isEmpty());
    assertNull(result.diff());
  }

  @Test
  void passLimitLeavesSkippedFixes() throws IOException {
    Path file = Fx.write(dir, "A.java", "class A { String s = \"xxxx\"; }\n");
    FixResult result = linter(Fx.shrink("shrink", "xx", "x")).fix(Fx.request(dir).build(), 1, false);
    assertEquals("class A { String s = \"xx\"; }\n", Files.readString(file));
    assertEquals(2, result.applied());
    assertEquals(1, result.skipped());
    assertEquals(2, result.passes());
    assertEquals(1, result.remaining().findings().size());
  }

  @Test
  void dryRunProducesADiffAndTouchesNothing() throws IOException {
    String original = "class A {\n  String s = \"xxxx\";\n}\n";
    Path file = Fx.write(dir, "sub/A.java", original);
    FixResult result = linter(Fx.shrink("shrink", "xx", "x")).fix(Fx.request(dir).build(), 10, true);
    assertEquals(original, Files.readString(file));
    assertEquals("--- a/sub/A.java\n+++ b/sub/A.java\n@@ -1,3 +1,3 @@\n class A {\n-  String s = \"xxxx\";\n"
        + "+  String s = \"x\";\n }\n", result.diff());
    assertEquals(List.of(file), result.changedFiles());
  }

  @Test
  void filesWithoutFixesAreNotTouched() throws IOException {
    Path other = Fx.write(dir, "B.java", "class B {}\n");
    Path file = Fx.write(dir, "A.java", "class A { String s = \"xx\"; }\n");
    FixResult result = linter(Fx.shrink("shrink", "xx", "x")).fix(Fx.request(dir).build(), 5, false);
    assertEquals(List.of(file), result.changedFiles());
    assertEquals("class B {}\n", Files.readString(other));
    assertEquals(2, result.passes());
  }

  @Test
  void nothingToFixStopsAfterOnePass() throws IOException {
    Fx.write(dir, "A.java", "class A {}\n");
    FixResult result = linter(Fx.shrink("shrink", "xx", "x")).fix(Fx.request(dir).build(), 5, false);
    assertEquals(0, result.applied());
    assertEquals(1, result.passes());
    assertTrue(result.changedFiles().isEmpty());
  }

  @Test
  void fixesThatCannotBeAppliedAreSkipped() throws IOException {
    Fx.write(dir, "A.java", "class A {}\n");
    Rule bad = Fx.rule(Fx.meta("bad-fix", Tier.SYNTAX, Level.WARN), ctx -> new FileCheck() {
      @Override
      public void finish() {
        ctx.report("Broken fix.", 0, 1, Fix.of("Past the end.", TextEdit.insert(9999, "x")));
      }
    });
    FixResult result = linter(bad).fix(Fx.request(dir).build(), 5, false);
    assertEquals(0, result.applied());
    assertEquals(1, result.skipped());
    assertEquals(1, result.passes());
  }

  @Test
  void fixesThatChangeNothingEndTheLoop() throws IOException {
    Fx.write(dir, "A.java", "class A { String s = \"xx\"; }\n");
    FixResult result = linter(Fx.shrink("same", "xx", "xx")).fix(Fx.request(dir).build(), 9, false);
    assertEquals(1, result.applied());
    assertEquals(1, result.passes());
    assertTrue(result.changedFiles().isEmpty());
  }

  @Test
  void passLimitMustBePositive() {
    Linter linter = linter();
    LintRequest request = Fx.request(dir).build();
    assertThrows(IllegalArgumentException.class, () -> linter.fix(request, 0, false));
  }

  @Test
  void suppressedFindingsAreNotFixed() throws IOException {
    Path file = Fx.write(dir, "A.java", "class A {\n  // jlint:ignore shrink -- keep\n  String s = \"xx\";\n}\n");
    FixResult result = linter(Fx.shrink("shrink", "xx", "x")).fix(Fx.request(dir).build(), 3, false);
    assertEquals(0, result.applied());
    assertTrue(Files.readString(file).contains("\"xx\""));
  }
}
