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
import java.util.Map;
import org.junit.jupiter.api.Test;

class SummarySentenceTest {

  private static final RuleHarness HARNESS = RuleHarness.of(new SummarySentence());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new SummarySentence());
  }

  @Test
  void acceptsAGoodSummaryInBothStyles() {
    HARNESS.assertClean("""
        /**
         * Adds two numbers.
         *
         * <p>Overflow wraps around silently.
         */
        class A {}

        /// Adds two numbers.
        ///
        /// Overflow wraps around silently.
        class B {}
        """);
  }

  @Test
  void reportsAMissingPeriodWithTheSummaryRange() {
    String source = "/** Adds two numbers */\nclass A {}\n";
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(1, findings.size());
    assertEquals("The summary sentence must end with a period.", findings.getFirst().message());
    assertEquals("Adds two numbers", RuleHarness.covered(source, findings.getFirst()));

    String markdown = "/// Adds two numbers\nclass A {}\n";
    findings = HARNESS.lint(markdown);
    assertEquals(1, findings.size());
    assertEquals("Adds two numbers", RuleHarness.covered(markdown, findings.getFirst()));
  }

  @Test
  void reportsACommentWithoutASummary() {
    HARNESS.assertFindings("""
        /** */ // expect: summary-sentence "no summary"
        class A {}
        """);
    String tagsOnly = "/**\n * @param a the value\n */\nclass B {}\n";
    List<Finding> findings = HARNESS.lint(tagsOnly);
    assertEquals(1, findings.size());
    assertEquals("/**", RuleHarness.covered(tagsOnly, findings.getFirst()));
  }

  @Test
  void aSecondSentenceInTheFirstParagraphIsReported() {
    String source = "/** Adds two numbers. Overflow wraps around silently. */\nclass A {}\n";
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(1, findings.size());
    assertEquals("Overflow", RuleHarness.covered(source, findings.getFirst()));

    String lines = """
        /**
         * Adds two numbers.
         * Overflow wraps around silently.
         */
        class B {}
        """;
    findings = HARNESS.lint(lines);
    assertEquals(1, findings.size());
    assertEquals("Overflow", RuleHarness.covered(lines, findings.getFirst()));

    String markdown = "/// Adds two numbers.\n/// Overflow wraps around.\nclass C {}\n";
    findings = HARNESS.lint(markdown);
    assertEquals(1, findings.size());
    assertEquals("Overflow", RuleHarness.covered(markdown, findings.getFirst()));
  }

  @Test
  void singleSentenceCanBeTurnedOff() {
    HARNESS.options(Map.of("single-sentence", false)).assertClean("""
        /** Adds two numbers. Overflow wraps around silently. */
        class A {}
        """);
  }

  @Test
  void aNewParagraphIsNotASecondSentence() {
    HARNESS.assertClean("""
        /**
         * Adds two numbers.
         *
         * Overflow wraps around.
         */
        class A {}

        /**
         * Adds numbers.
         * <ul><li>one</li></ul>
         */
        class B {}
        """);
  }

  @Test
  void abbreviationsDoNotEndTheSummary() {
    HARNESS.assertClean("""
        /** Adds numbers, e.g. integers. */
        class A {}
        """);
  }

  @Test
  void forbiddenStartsAreReportedCaseInsensitively() {
    RuleHarness harness = HARNESS.options(Map.of("forbidden-starts", List.of("This method", "A ")));
    String source = "class X {\n  /** this method adds. */\n  void add() {}\n}\n";
    List<Finding> findings = harness.lint(source);
    assertEquals(1, findings.size());
    assertEquals("this method", RuleHarness.covered(source, findings.getFirst()));
    assertEquals("The summary sentence must not start with 'this method'.", findings.getFirst().message());
    harness.assertClean("/** Adds. */\nclass Y {}\n");
    harness.assertClean("/** This methods adds. */\nclass Y {}\n");
  }

  @Test
  void inheritDocAndInlineReturnAreSkipped() {
    HARNESS.assertClean("""
        class A {
          /** {@inheritDoc} */
          void a() {}

          /** {@return the value} */
          int b() {
            return 1;
          }
        }
        """);
  }
}
