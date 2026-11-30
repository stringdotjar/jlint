/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import org.junit.jupiter.api.Test;

class CommentMarkupTest {

  private static final RuleHarness HARNESS = RuleHarness.of(new CommentMarkup());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new CommentMarkup());
  }

  @Test
  void reportsMarkupWithExactRanges() {
    String source = """
        class A {
          // Keeps the **cache** and `code` and __this__ warm.
          int a;
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(3, findings.size());
    assertEquals("**cache**", RuleHarness.covered(source, findings.get(0)));
    assertEquals("`code`", RuleHarness.covered(source, findings.get(1)));
    assertEquals("__this__", RuleHarness.covered(source, findings.get(2)));
  }

  @Test
  void reportsHeadingsAndBlockComments() {
    String source = """
        class A {
          // # Title
          /*
           * ## Subtitle
           * Some `value` here.
           */
          int a;
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(3, findings.size());
    assertEquals("#", RuleHarness.covered(source, findings.get(0)));
    assertEquals("##", RuleHarness.covered(source, findings.get(1)));
    assertEquals("`value`", RuleHarness.covered(source, findings.get(2)));
  }

  @Test
  void documentationCommentsAndCodeAreIgnored() {
    HARNESS.assertClean("""
        class A {
          /** Keeps the `cache` and {@code x} warm. */
          int a;
          /// Keeps the **cache** warm.
          int b;
          // int x = a * b;
          // foo(`x`);
          // NOSONAR `reason`
          // a ** b is a power
          // my_var and a_b_c ok
        }
        """);
  }
}
