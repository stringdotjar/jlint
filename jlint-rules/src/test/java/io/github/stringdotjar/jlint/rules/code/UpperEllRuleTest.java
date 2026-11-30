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

class UpperEllRuleTest {

  private final RuleHarness harness = RuleHarness.of(new UpperEllRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new UpperEllRule());
  }

  @Test
  void reportsAllRadixes() {
    String source = """
        class A {
          long a = 1l; // expect: upper-ell
          long b = 0xFFl; // expect: upper-ell
          long c = 017l; // expect: upper-ell
          long d = 0b101l; // expect: upper-ell
          long e = 1_000l; // expect: upper-ell
          long f = 1L;
          long g = 0xFFL;
          int h = 1;
          float i = 1f;
          double j = 1d;
          String s = "1l";
          long k = 1; // 2l
        }
        """;
    harness.assertFindings(source);
    assertEquals(source.replace("1l;", "1L;").replace("0xFFl", "0xFFL").replace("017l", "017L")
        .replace("0b101l", "0b101L").replace("1_000l", "1_000L").replace("\"1L\"", "\"1l\""), harness.fix(source));
  }

  @Test
  void rangeCoversTheWholeLiteral() {
    String source = "class A { long a = 12l; }";
    List<Finding> findings = harness.lint(source);
    assertEquals("12l", RuleHarness.covered(source, findings.getFirst()));
  }

  @Test
  void modernSyntax() {
    harness.assertClean("""
        record R(long v) {}
        class A {
          long f(Object o) {
            return switch (o) {
              case Long l when l > 5L -> l;
              default -> 0L;
            };
          }
        }
        """);
  }
}
