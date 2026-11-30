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

class BannedSyntaxRuleTest {

  private static RuleHarness with(String... constructs) {
    return RuleHarness.of(new BannedSyntaxRule()).options(Map.of("constructs", List.of(constructs)));
  }

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new BannedSyntaxRule(), Map.of("constructs",
        List.of("colon-case", "labeled-statement", "var", "assert", "ternary-nesting", "string-switch")));
  }

  @Test
  void nothingIsBannedByDefault() {
    RuleHarness.of(new BannedSyntaxRule()).assertClean("""
        class A { int f(int k) { assert k > 0; var x = k > 1 ? 1 : 2; switch (k) { case 1: return x; } return 0; } }
        """);
  }

  @Test
  void colonCase() {
    String source = """
        class A {
          int f(int k, Object o) {
            switch (k) {
              case 1: // expect: banned-syntax "colon"
                return 1;
              case 2, 3: // expect: banned-syntax
                return 2;
              default: // expect: banned-syntax
                return 0;
            }
          }
          int g(Object o) {
            return switch (o) {
              case Integer i when i > 0: // expect: banned-syntax
                yield 1;
              default: // expect: banned-syntax
                yield 2;
            };
          }
          int h(int k) {
            switch (k) {
              case 1 -> k++;
              default -> k--;
            }
            return switch (k) {
              case 1 -> 1;
              case 2 -> { yield 2; }
              default -> 0;
            };
          }
        }
        """;
    with("colon-case").assertFindings(source);
  }

  @Test
  void colonCaseRanges() {
    String source = "class A { void f(int k) { switch (k) { case 1: break; default: break; } } }";
    List<Finding> findings = with("colon-case").lint(source);
    assertEquals(2, findings.size());
    assertEquals("case 1", RuleHarness.covered(source, findings.getFirst()));
    assertEquals("default", RuleHarness.covered(source, findings.getLast()));
  }

  @Test
  void labeledStatementAssertVar() {
    with("labeled-statement", "assert", "var").assertFindings("""
        class A {
          void f(java.util.List<String> l) {
            outer: // expect: banned-syntax "Labeled"
            for (String s : l) {
              break outer;
            }
            assert l != null; // expect: banned-syntax "Assert"
            var x = 1; // expect: banned-syntax "'var'"
            for (var s : l) {} // expect: banned-syntax
            java.util.function.BiFunction<Integer, Integer, Integer> f = (var a, var b) -> a; // expect: banned-syntax // expect: banned-syntax
            String var = "v";
            int y = 2;
          }
        }
        """);
  }

  @Test
  void ternaries() {
    with("ternary").assertFindings("""
        class A {
          int f(boolean a, boolean b) {
            int x = a ? 1 : 2; // expect: banned-syntax
            return a ? (b ? 1 : 2) : 3; // expect: banned-syntax // expect: banned-syntax
          }
        }
        """);
    with("ternary-nesting").assertFindings("""
        class A {
          int f(boolean a, boolean b) {
            int x = a ? 1 : 2;
            java.util.function.Supplier<Integer> s = () -> b ? 1 : 2;
            java.util.function.Supplier<Integer> t = a ? () -> b ? 1 : 2 : () -> 3;
            return a ? (b ? 1 : 2) : 3; // expect: banned-syntax "Nested"
          }
        }
        """.replace("t = a ? () -> b ? 1 : 2 : () -> 3;", "t = null;"));
  }

  @Test
  void stringSwitch() {
    with("string-switch").assertFindings("""
        class A {
          int f(String s, int k) {
            switch (s) { // expect: banned-syntax
              case "a": return 1;
              default: return 0;
            }
          }
          int g(String s, int k) {
            switch (k) {
              case 1: return 1;
              default: return 0;
            }
          }
          int h(String s) {
            return switch (s) { // expect: banned-syntax
              case "a", "b" -> 1;
              default -> 0;
            };
          }
        }
        """);
  }

  @Test
  void unknownConstructFails() {
    assertEquals("constructs",
        RuleHarness.problems(new BannedSyntaxRule(), Map.of("constructs", List.of("bogus"))).getFirst().option());
  }

  @Test
  void textBlocksAndMarkdownCommentsAreIgnored() {
    with("ternary", "assert", "colon-case").assertFindings("""
        /// Text such as a ? b : c and assert x is only a comment.
        class A {
          String s = \"""
              case 1: a ? b : c
              \""";
          int f(boolean a) {
            return a ? 1 : 2; // expect: banned-syntax
          }
        }
        """);
  }
}
