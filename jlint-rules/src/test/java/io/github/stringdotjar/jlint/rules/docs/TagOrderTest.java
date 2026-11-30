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

class TagOrderTest {

  private static final RuleHarness HARNESS = RuleHarness.of(new TagOrder());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new TagOrder());
  }

  @Test
  void acceptsTheDefaultOrder() {
    HARNESS.assertClean("""
        class A {
          /**
           * Adds.
           *
           * @param a the value
           * @return the result
           * @throws Exception always
           * @exception Error never
           * @deprecated old
           */
          int add(int a) {
            return a;
          }
        }
        """);
  }

  @Test
  void reportsATagThatComesTooLate() {
    String source = """
        class A {
          /**
           * Adds.
           *
           * @return the result
           * @param a the value
           */
          int add(int a) {
            return a;
          }
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(1, findings.size());
    assertEquals("The @param tag must come before @return.", findings.getFirst().message());
    assertEquals("@param", RuleHarness.covered(source, findings.getFirst()));
  }

  @Test
  void worksForMarkdownComments() {
    String source = """
        class A {
          /// Adds.
          ///
          /// @return the result
          /// @param a the value
          int add(int a) {
            return a;
          }
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(1, findings.size());
    assertEquals("@param", RuleHarness.covered(source, findings.getFirst()));
  }

  @Test
  void unlistedTagsMayAppearAnywhere() {
    HARNESS.assertClean("""
        class A {
          /**
           * Adds.
           *
           * @since 1
           * @param a the value
           * @see Object
           * @return the result
           * @author me
           */
          int add(int a) {
            return a;
          }
        }
        """);
  }

  @Test
  void customOrderIsRespected() {
    RuleHarness custom = HARNESS.options(Map.of("order", List.of("@return", "param")));
    String source = """
        class A {
          /**
           * Adds.
           *
           * @param a the value
           * @return the result
           */
          int add(int a) {
            return a;
          }
        }
        """;
    List<Finding> findings = custom.lint(source);
    assertEquals(1, findings.size());
    assertEquals("@return", RuleHarness.covered(source, findings.getFirst()));
    custom.assertClean("""
        class A {
          /**
           * Adds.
           *
           * @return the result
           * @param a the value
           */
          int add(int a) {
            return a;
          }
        }
        """);
  }
}
