/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

class RuleHarnessTest {

  private static Rule rule(List<CodeExample> examples) {
    return rule(examples, true, true);
  }

  private static Rule rule(List<CodeExample> examples, boolean fixable, boolean fixes) {
    RuleMeta.Builder builder = RuleMeta.builder("test-rule").category(Category.STYLE).summary("Flags fields named bad.")
        .option(OptionSpec.string("name", "bad", "The flagged field name."));
    if (fixable) {
      builder.fixable();
    }
    for (CodeExample example : examples) {
      builder.example(example);
    }
    RuleMeta meta = builder.build();
    return new Rule() {
      @Override
      public RuleMeta meta() {
        return meta;
      }

      @Override
      public FileCheck start(RuleContext ctx) {
        String name = ctx.options().string("name");
        return new FileCheck() {
          @Override
          public Set<Tree.Kind> kinds() {
            return Set.of(Tree.Kind.VARIABLE);
          }

          @Override
          public void enter(TreePath path) {
            VariableTree variable = (VariableTree) path.getLeaf();
            if (variable.getName().contentEquals(name)) {
              int start = ctx.startOf(variable);
              int nameAt = ctx.source().indexOf(name, start);
              ctx.report("Field " + name + " is bad.", start, ctx.endOf(variable), fixes
                  ? Fix.of("Rename it.", TextEdit.replace(nameAt, nameAt + name.length(), "good")) : null);
            }
          }
        };
      }
    };
  }

  private static final String CLASS = "class A {\n  int bad = 1;\n}\n";

  @Test
  void markersMatchFindings() {
    RuleHarness harness = RuleHarness.of(rule(List.of()));
    harness.assertFindings("class A {\n  int bad = 1; // expect: test-rule\n  int ok;\n}\n");
    harness.assertFindings("class A {\n  int bad = 1; // expect: test-rule \"is bad\"\n}\n");
    harness.assertFindings("class A {\n  int ok;\n}\n");
    harness.assertFindings(RuleHarness.fixture("Sample.java"));
  }

  @Test
  void severalMarkersOnOneLine() {
    harness().assertFindings("class A {\n  int bad = 1; int bad2 = 2; // expect: test-rule\n}\n");
    RuleHarness two = RuleHarness.of(rule(List.of())).options(Map.of("name", "x"));
    two.assertFindings("class A {\n  int x = 1; int x2 = 2; // expect: test-rule\n}\n");
    assertThrows(AssertionFailedError.class, () -> RuleHarness.of(rule(List.of()))
        .assertFindings("class A {\n  int bad = 1; // expect: test-rule // expect: test-rule\n}\n"));
  }

  private static RuleHarness harness() {
    return RuleHarness.of(rule(List.of()));
  }

  @Test
  void mismatchesFail() {
    assertThrows(AssertionFailedError.class, () -> harness().assertFindings(CLASS));
    assertThrows(AssertionFailedError.class,
        () -> harness().assertFindings("class A {\n  int ok; // expect: test-rule\n}\n"));
    assertThrows(AssertionFailedError.class,
        () -> harness().assertFindings("class A {\n  int bad = 1; // expect: test-rule \"nope\"\n}\n"));
    assertThrows(AssertionFailedError.class,
        () -> harness().assertFindings("class A {\n  int bad = 1; // expect: other-rule\n}\n"));
    assertThrows(AssertionFailedError.class, () -> harness().assertClean(CLASS));
  }

  @Test
  void parseErrorsAreUnexpectedFindings() {
    assertThrows(AssertionFailedError.class, () -> harness().assertFindings("class A { int = ; }"));
  }

  @Test
  void assertCleanAndOptions() {
    harness().assertClean("class A { int ok; }");
    RuleHarness renamed = harness().options(Map.of("name", "ok"));
    assertEquals(1, renamed.lint("class A { int ok; }").size());
    assertThrows(IllegalStateException.class, () -> harness().options(Map.of("nope", 1)).lint(CLASS));
  }

  @Test
  void fixesRunThroughTheEngine() {
    harness().assertFix(CLASS, "class A {\n  int good = 1;\n}\n");
    assertEquals("class A { int ok; }", harness().fix("class A { int ok; }"));
  }

  @Test
  void rangesAreReadable() {
    List<Finding> findings = harness().lint(CLASS);
    assertEquals("int bad = 1;", RuleHarness.covered(CLASS, findings.getFirst()));
  }

  @Test
  void fileAndReleaseAreApplied() {
    RuleHarness nested = harness().file("src/main/java/p/A.java").release(21);
    assertEquals(1, nested.lint("package p;\nclass A { int bad; }\n").size());
    assertTrue(harness().release(8).lint("record R(int bad) {}").stream()
        .anyMatch(f -> f.ruleId().equals("jlint/parse-error")));
  }

  @Test
  void examplesAreVerified() {
    RuleHarness.verifyExamples(rule(List.of(CodeExample.good("class A { int ok; }"),
        CodeExample.bad("class A { int bad; }"))));
    RuleHarness.verifyExamples(rule(List.of(CodeExample.bad("class A { int x; }"))), Map.of("name", "x"));
    assertThrows(AssertionFailedError.class, () -> RuleHarness.verifyExamples(rule(List.of())));
    assertThrows(AssertionFailedError.class,
        () -> RuleHarness.verifyExamples(rule(List.of(CodeExample.good("class A { int bad; }")))));
    assertThrows(AssertionFailedError.class,
        () -> RuleHarness.verifyExamples(rule(List.of(CodeExample.bad("class A { int ok; }")))));
    assertThrows(AssertionFailedError.class,
        () -> RuleHarness.verifyExamples(rule(List.of(CodeExample.good("class A { int = ; }")))));
  }

  @Test
  void fixableMetadataMatchesTheExamples() {
    List<CodeExample> examples = List.of(CodeExample.bad("class A { int bad; }"));
    RuleHarness.verifyExamples(rule(examples, false, false));
    assertThrows(AssertionFailedError.class, () -> RuleHarness.verifyExamples(rule(examples, true, false)));
    assertThrows(AssertionFailedError.class, () -> RuleHarness.verifyExamples(rule(examples, false, true)));
  }

  @Test
  void missingFixtureFails() {
    assertThrows(UncheckedIOException.class, () -> RuleHarness.fixture("Nope.java"));
  }

  @Test
  void severalFilesAreLintedTogether() {
    RuleHarness harness = harness();
    harness.assertFindings(Map.of(
        "p/A.java", "package p;\nclass A {\n  int bad; // expect: test-rule\n}\n",
        "p/B.java", "package p;\nclass B {\n  int good;\n  int bad; // expect: test-rule\n}\n"));
    harness.assertClean(Map.of("p/C.java", "package p;\nclass C { int ok; }\n"));
    assertThrows(AssertionFailedError.class,
        () -> harness.assertClean(Map.of("p/A.java", "package p;\nclass A { int bad; }\n")));
    assertThrows(AssertionFailedError.class, () -> harness.assertFindings(Map.of(
        "p/A.java", "package p;\nclass A {\n  int bad; // expect: test-rule\n}\n",
        "p/B.java", "package p;\nclass B {\n  int bad;\n}\n")));
    List<Finding> findings = harness.lint(Map.of("p/A.java", "package p;\nclass A { int bad; }\n"));
    assertEquals("A.java", findings.getFirst().file().getFileName().toString());
  }

  @Test
  void typedRulesRunTypedWithAnEmptyClassPath() {
    Rule typed = new Rule() {
      @Override
      public RuleMeta meta() {
        return RuleMeta.builder("typed-test").category(Category.STYLE).tier(Tier.TYPED).level(Level.WARN)
            .summary("Reports resolved fields.").build();
      }

      @Override
      public @Nullable FileCheck start(RuleContext ctx) {
        return new FileCheck() {
          @Override
          public Set<Tree.Kind> kinds() {
            return Set.of(Tree.Kind.VARIABLE);
          }

          @Override
          public void enter(TreePath path) {
            if (ctx.typed() && ctx.trees().orElseThrow().getElement(path) != null) {
              ctx.report("Resolved.", path.getLeaf());
            }
          }
        };
      }
    };
    RuleHarness.of(typed).assertFindings("class A {\n  String s; // expect: typed-test\n}\n");
    List<Finding> broken = RuleHarness.of(typed).lint("class A { Missing m; }");
    assertTrue(broken.stream().anyMatch(f -> f.ruleId().equals("jlint/typed-errors")));
  }
}
