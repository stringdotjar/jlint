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

class NoSectionCommentsTest {

  private static final RuleHarness HARNESS = RuleHarness.of(new NoSectionComments());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new NoSectionComments());
  }

  @Test
  void reportsDividerLines() {
    HARNESS.assertFindings("""
        class A {
          // ------------ // expect: no-section-comments
          int a;
          // ====== // expect: no-section-comments
          int b;
          /* ***** */ // expect: no-section-comments
          int c;
          // ---- Getters ---- // expect: no-section-comments
          int d;
          ////////// // expect: no-section-comments
          int e;
          // #### Helpers // expect: no-section-comments
          int f;
        }
        """);
  }

  @Test
  void reportsMultiLineBlockDividers() {
    String source = """
        class A {
          /*
           * ----------
           * Section
           * ----------
           */
          int a;
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(1, findings.size());
    assertEquals(source.indexOf("/*"), findings.getFirst().range().start());
  }

  @Test
  void ordinaryCommentsPass() {
    HARNESS.assertClean("""
        class A {
          // Getters.
          // a - b
          // Items: -- see below
          // --- three only
          /* A block comment. */
          /**
           * Documentation with a rule.
           * ----------
           */
          int a;
          // *** note
        }
        """.replace("          // *** note\n", ""));
  }

  @Test
  void minRunControlsTheLength() {
    String source = "class A {\n  // ---\n  int a;\n}\n";
    HARNESS.assertClean(source);
    assertEquals(1, HARNESS.options(Map.of("min-run", 3)).lint(source).size());
    HARNESS.options(Map.of("min-run", 8)).assertClean("class A {\n  // -------\n  int a;\n}\n");
  }
}
