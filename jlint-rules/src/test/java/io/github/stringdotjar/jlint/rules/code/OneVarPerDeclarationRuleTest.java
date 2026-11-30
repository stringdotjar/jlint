/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OneVarPerDeclarationRuleTest {

  private final RuleHarness harness = RuleHarness.of(new OneVarPerDeclarationRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new OneVarPerDeclarationRule());
  }

  @Test
  void reportsFieldsAndLocals() {
    harness.assertFindings("""
        class A {
          int a, b; // expect: one-var-per-declaration "'b'"
          private static final int X = 1, Y = 2; // expect: one-var-per-declaration
          int c;
          void f() {
            int d = 0, e = 1, g; // expect: one-var-per-declaration "'e'" // expect: one-var-per-declaration "'g'"
            int h;
            for (int i = 0, n = 3; i < n; i++) {}
          }
        }
        """);
  }

  @Test
  void rangeCoversTheExtraDeclarator() {
    String source = "class A { int a, b = 2; }";
    List<Finding> findings = harness.lint(source);
    assertEquals("b = 2", RuleHarness.covered(source, findings.getFirst()));
  }

  @Test
  void forInitOption() {
    RuleHarness strict = harness.options(Map.of("allow-for-init", false));
    strict.assertFindings("""
        class A {
          void f() {
            for (int i = 0, n = 3; i < n; i++) {} // expect: one-var-per-declaration
          }
        }
        """);
    assertEquals(1, strict.lint("class A { void f() { for (int i = 0, n = 3; i < n; i++) {} } }").size());
    assertEquals("class A { void f() { for (int i = 0, n = 3; i < n; i++) {} } }",
        strict.fix("class A { void f() { for (int i = 0, n = 3; i < n; i++) {} } }"));
  }

  @Test
  void splitsDeclarations() {
    harness.assertFix("""
        class A {
          private static final int X = 1, Y = 2;
          int a, b;
          void f() {
            final long d = 0, e = 1;
            String s = "a,b", t;
          }
        }
        """, """
        class A {
          private static final int X = 1;
          private static final int Y = 2;
          int a;
          int b;
          void f() {
            final long d = 0;
            final long e = 1;
            String s = "a,b";
            String t;
          }
        }
        """);
  }

  @Test
  void skipsFixesItCannotDoSafely() {
    String arrays = "class A { int a[], b; }";
    assertEquals(1, harness.lint(arrays).size());
    assertEquals(arrays, harness.fix(arrays));
    String comment = "class A { int a, /* c */ b; }";
    assertEquals(1, harness.lint(comment).size());
    assertEquals(comment, harness.fix(comment));
  }

  @Test
  void modernSyntax() {
    harness.assertClean("""
        record R(int a, int b) {}
        enum E { A, B, C }
        class A {
          void f(Object o) {
            if (o instanceof R(int x, int y)) {}
            try (var r = new java.io.StringReader("")) {} catch (Exception _) {}
            java.util.function.BiFunction<Integer, Integer, Integer> f = (p, q) -> p + q;
          }
        }
        """);
  }
}
