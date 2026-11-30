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

class NeedBracesRuleTest {

  private final RuleHarness harness = RuleHarness.of(new NeedBracesRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new NeedBracesRule());
  }

  @Test
  void acceptsBlocksAndElseIf() {
    harness.assertClean("""
        class A {
          void f(int x, int[] a) {
            if (x > 0) {
              x++;
            } else if (x < 0) {
              x--;
            } else {
              x = 0;
            }
            for (int i = 0; i < 3; i++) {}
            for (int v : a) { x += v; }
            while (x > 0) { x--; }
            do { x++; } while (x < 3);
          }
        }
        """);
  }

  @Test
  void reportsEveryBody() {
    harness.assertFindings("""
        class A {
          void f(int x, int[] a) {
            if (x > 0) x++; // expect: need-braces "'if'"
            else x--; // expect: need-braces "'else'"
            for (int i = 0; i < 3; i++) x++; // expect: need-braces "'for' loop"
            for (int v : a) x += v; // expect: need-braces
            while (x > 0) x--; // expect: need-braces "'while'"
            do x++; while (x < 3); // expect: need-braces "'do'"
            if (x > 0) { x++; } else if (x < 0) x--; // expect: need-braces
          }
        }
        """);
  }

  @Test
  void fixesSameLineAndMultiLineBodies() {
    harness.assertFix("""
        class A {
          void f(int x) {
            if (x > 0) x++;
            else x--;
            while (x > 0)
              x--;
            do x++; while (x < 3);
          }
        }
        """, """
        class A {
          void f(int x) {
            if (x > 0) { x++; }
            else { x--; }
            while (x > 0) {
              x--;
            }
            do { x++; } while (x < 3);
          }
        }
        """);
  }

  @Test
  void emptyLoopBodies() {
    String source = """
        class A {
          void f(int x) {
            while (x-- > 0); // expect: need-braces "empty statement"
            for (;;); // expect: need-braces
          }
        }
        """;
    harness.assertFindings(source);
    assertEquals("""
        class A {
          void f(int x) {
            while (x-- > 0) {} // expect: need-braces "empty statement"
            for (;;) {} // expect: need-braces
          }
        }
        """, harness.fix(source));
    harness.options(Map.of("allow-empty-loop-body", true)).assertClean(source);
  }

  @Test
  void singleLineIfOption() {
    RuleHarness lenient = harness.options(Map.of("allow-single-line-if", true));
    lenient.assertFindings("""
        class A {
          void f(int x) {
            if (x > 0) x++; else x--;
            if (x > 0)
              x++; // expect: need-braces
            while (x > 0) x--; // expect: need-braces
          }
        }
        """);
  }

  @Test
  void noFixWhenACommentSitsInTheHeader() {
    String source = "class A { void f(int x) { if (x > 0) /* c */ x++; } }";
    assertEquals(1, harness.lint(source).size());
    assertEquals(source, harness.fix(source));
  }

  @Test
  void modernSyntax() {
    harness.assertFindings("""
        class A {
          int f(Object o) {
            if (o instanceof String s && !s.isEmpty()) return 1; // expect: need-braces
            for (var e : java.util.List.of(1)) { if (e > 0) { return e; } }
            return switch (o) {
              case Integer i when i > 0 -> i;
              case String _ -> 0;
              default -> -1;
            };
          }
        }
        """);
  }

  @Test
  void textBlocksDoNotConfuseTheFix() {
    harness.assertFix("""
        class A {
          String f(boolean a) {
            if (a) return \"""
                if (x) y
                \"""; // c )
            return "";
          }
        }
        """, """
        class A {
          String f(boolean a) {
            if (a) { return \"""
                if (x) y
                \"""; } // c )
            return "";
          }
        }
        """);
  }
}
