/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.Tier;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SuppressionTest {

  @TempDir
  Path dir;

  private LintResult lint(String source) {
    return lint(source, Fx.text("todo", "TODO"), Fx.text("fixme", "FIXME"));
  }

  private LintResult lint(String source, Rule... rules) {
    Fx.write(dir, "A.java", source);
    RuleRegistry registry = Fx.registry(rules);
    return new Linter(registry, Fx.config(registry, dir, "")).lint(Fx.request(dir).build());
  }

  @Test
  void commentSuppressesTheNextCodeLine() {
    LintResult result = lint("""
        class A {
          // jlint:ignore todo -- legacy marker
          int a; // TODO
          int b; // TODO
        }
        """);
    assertEquals(List.of("todo@A.java:4"), Fx.summary(result));
    assertEquals(1, result.suppressed());
  }

  @Test
  void commentSkipsBlankAndCommentOnlyLines() {
    LintResult result = lint("""
        class A {
          // jlint:ignore todo -- skip over gaps

          /* an explanation
             over two lines */
          // another comment
          int a; // TODO
          int b; // TODO
        }
        """);
    assertEquals(List.of("todo@A.java:8"), Fx.summary(result));
  }

  @Test
  void trailingCommentSuppressesItsOwnLine() {
    LintResult result = lint("""
        class A {
          int a; // TODO jlint:ignore
          int b; /* TODO */ // jlint:ignore todo -- same line
          int c; // TODO
        }
        """);
    assertEquals(List.of("todo@A.java:2", "todo@A.java:4"), Fx.summary(result));
  }

  @Test
  void severalIdsAndAll() {
    LintResult result = lint("""
        class A {
          // jlint:ignore todo, fixme -- both
          int a; // TODO FIXME
          // jlint:ignore all -- everything
          int b; // TODO FIXME
          int c; // TODO
        }
        """);
    assertEquals(List.of("todo@A.java:6"), Fx.summary(result));
    assertEquals(4, result.suppressed());
  }

  @Test
  void missingReasonWarnsButStillSuppresses() {
    LintResult result = lint("""
        class A {
          // jlint:ignore todo
          int a; // TODO
          // jlint:ignore todo --
          int b; // TODO
        }
        """);
    assertEquals(List.of("jlint/suppression@A.java:2", "jlint/suppression@A.java:4"), Fx.summary(result));
    assertEquals(Level.WARN, result.findings().getFirst().level());
    assertTrue(result.findings().getFirst().message().contains("needs a reason"));
  }

  @Test
  void malformedAndUnknownDirectives() {
    LintResult result = lint("""
        class A {
          // jlint:ignore -- nothing named
          int a;
          // jlint:ignore no-such-rule -- typo
          int b;
          // jlint:ignoreall todo
          // jlint:ignored
          // just a comment
        }
        """);
    assertEquals(List.of("jlint/suppression@A.java:2", "jlint/suppression@A.java:4"), Fx.summary(result));
    assertTrue(result.findings().get(1).message().contains("no-such-rule"));
  }

  @Test
  void unusedSuppressionsAreReportedPerId() {
    LintResult result = lint("""
        class A {
          // jlint:ignore todo, fixme -- only one is needed
          int a; // TODO
          // jlint:ignore all -- nothing here
          int b;
          // jlint:ignore todo -- dangling at the end
        }
        """);
    assertEquals(List.of("jlint/unused-suppression@A.java:2", "jlint/unused-suppression@A.java:4",
        "jlint/unused-suppression@A.java:6"), Fx.summary(result));
    assertTrue(result.findings().getFirst().message().contains("'fixme'"));
  }

  @Test
  void unusedSuppressionIsNotReportedForRulesThatDidNotRun() {
    Fx.write(dir, "A.java", "class A {\n  // jlint:ignore todo -- off here\n  int a;\n}\n");
    RuleRegistry registry = Fx.registry(Fx.text("todo", "TODO"));
    LintResult result = new Linter(registry, Fx.config(registry, dir, "rules:\n  todo: off\n"))
        .lint(Fx.request(dir).build());
    assertTrue(result.findings().isEmpty());
  }

  @Test
  void unusedSuppressionIsNotReportedForSkippedTypedRules() {
    Fx.write(dir, "A.java", "class A {\n  // jlint:ignore typed-one -- needs types\n  int a;\n}\n");
    Rule typed = Fx.rule(Fx.meta("typed-one", Tier.TYPED, Level.WARN), ctx -> null);
    RuleRegistry registry = Fx.registry(typed);
    LintResult result = new Linter(registry, Fx.config(registry, dir, "")).lint(Fx.request(dir).build());
    assertTrue(result.findings().isEmpty());
  }

  @Test
  void annotationSuppressesTheWholeDeclaration() {
    LintResult result = lint("""
        class A {
          @SuppressWarnings("jlint:todo")
          void f() {
            int a; // TODO
            int b; // TODO
          }

          void g() {} // TODO
        }
        """);
    assertEquals(List.of("todo@A.java:8"), Fx.summary(result));
    assertEquals(2, result.suppressed());
  }

  @Test
  void annotationOnClassFieldsAndVariablesAndArrays() {
    LintResult result = lint("""
        @SuppressWarnings({"unchecked", "jlint:todo", "jlint:fixme"})
        class A {
          int TODO_a; int FIXME_a;
          @java.lang.SuppressWarnings(value = "jlint:all")
          int TODO_b;
          void f() {
            @SuppressWarnings("jlint:todo") int TODO_c = 0;
          }
        }
        class B {
          int TODO_d;
        }
        """);
    assertEquals(List.of("todo@A.java:11"), Fx.summary(result));
  }

  @Test
  void annotationEntriesCanBeUnusedOrUnknown() {
    LintResult result = lint("""
        class A {
          @SuppressWarnings("jlint:todo")
          void f() {}
          @SuppressWarnings("jlint:bogus")
          void g() {}
          @SuppressWarnings("unchecked")
          @Deprecated
          void h() {}
          @SuppressWarnings(SOME_CONSTANT)
          void i() {}
        }
        """);
    assertEquals(List.of("jlint/unused-suppression@A.java:2", "jlint/suppression@A.java:4"), Fx.summary(result));
  }

  @Test
  void engineFindingsCannotBeSuppressed() {
    Rule bad = Fx.rule(Fx.meta("bad", Tier.SYNTAX, Level.WARN), ctx -> {
      throw new IllegalStateException("x");
    });
    LintResult result = lint("""
        // jlint:ignore jlint/rule-crash -- try to hide
        @SuppressWarnings("jlint:jlint/rule-crash")
        class A {}
        """, bad);
    assertEquals(List.of("jlint/rule-crash@A.java:1", "jlint/unused-suppression@A.java:1",
        "jlint/unused-suppression@A.java:2"), Fx.summary(result));
  }

  @Test
  void suppressionDiagnosticsCanBeTurnedOff() {
    Fx.write(dir, "A.java", "class A {\n  // jlint:ignore todo\n  int a; // TODO\n  // jlint:ignore fixme -- x\n}\n");
    RuleRegistry registry = Fx.registry(Fx.text("todo", "TODO"), Fx.text("fixme", "FIXME"));
    String yaml = "rules:\n  jlint/suppression: off\n  jlint/unused-suppression: off\n";
    LintResult result = new Linter(registry, Fx.config(registry, dir, yaml)).lint(Fx.request(dir).build());
    assertTrue(result.findings().isEmpty());
  }

  @Test
  void suppressedFindingKeepsLevelOfOthers() {
    LintResult result = lint("class A { // TODO\n}\n");
    Finding finding = result.findings().getFirst();
    assertEquals(Level.WARN, finding.level());
    assertEquals(0, result.suppressed());
  }

  @Test
  void directiveOnLastLineWithoutCodeAfterIsUnused() {
    LintResult result = lint("class A {}\n// jlint:ignore todo -- nothing follows");
    assertEquals(List.of("jlint/unused-suppression@A.java:2"), Fx.summary(result));
  }
}
