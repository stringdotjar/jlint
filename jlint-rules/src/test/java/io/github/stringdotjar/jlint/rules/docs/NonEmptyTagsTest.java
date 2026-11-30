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

class NonEmptyTagsTest {

  private static final RuleHarness HARNESS = RuleHarness.of(new NonEmptyTags());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new NonEmptyTags());
  }

  @Test
  void reportsEmptyTagsWithTheirRange() {
    String source = """
        class A {
          /**
           * Doubles.
           *
           * @param a
           * @return
           * @see Object
           */
          int twice(int a) {
            return a * 2;
          }
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(2, findings.size());
    assertEquals("The @param tag for 'a' has no description.", findings.get(0).message());
    assertEquals("@param a", RuleHarness.covered(source, findings.get(0)));
    assertEquals("The @return tag has no description.", findings.get(1).message());
    assertEquals("@return", RuleHarness.covered(source, findings.get(1)));
  }

  @Test
  void worksForMarkdownComments() {
    String source = """
        class A {
          /// Doubles.
          ///
          /// @param a
          /// @return the result
          int twice(int a) {
            return a * 2;
          }
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(1, findings.size());
    assertEquals("@param a", RuleHarness.covered(source, findings.getFirst()));
  }

  @Test
  void multiLineDescriptionsCount() {
    HARNESS.assertClean("""
        class A {
          /**
           * Doubles.
           *
           * @param a
           *     the value to double
           */
          int twice(int a) {
            return a * 2;
          }
        }
        """);
  }

  @Test
  void ignoreOptionControlsWhichTagsMayBeEmpty() {
    String source = """
        class A {
          /**
           * Doubles.
           *
           * @deprecated
           */
          int twice(int a) {
            return a * 2;
          }
        }
        """;
    assertEquals(1, HARNESS.lint(source).size());
    HARNESS.options(Map.of("ignore", List.of("@deprecated"))).assertClean(source);
  }
}
