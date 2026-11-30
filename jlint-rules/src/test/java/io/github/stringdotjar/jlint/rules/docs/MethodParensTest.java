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

class MethodParensTest {

  private static final RuleHarness HARNESS = RuleHarness.of(new MethodParens());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new MethodParens());
  }

  @Test
  void reportsBareMethodNamesInAllCommentKinds() {
    String source = """
        class Engine {
          // Calls ignite once per frame.
          void ignite() {}

          /** Stops the engine, see shutdown for details. */
          void shutdown() {}

          /// Runs refuel often.
          /* The refuel step. */
          void refuel() {}
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(4, findings.size());
    assertEquals("ignite", RuleHarness.covered(source, findings.get(0)));
    assertEquals("Write the method name as 'ignite()' with parentheses.", findings.get(0).message());
    assertEquals("shutdown", RuleHarness.covered(source, findings.get(1)));
    assertEquals("refuel", RuleHarness.covered(source, findings.get(2)));
    assertEquals("refuel", RuleHarness.covered(source, findings.get(3)));
  }

  @Test
  void writtenParenthesesAndCodeAreFine() {
    HARNESS.assertClean("""
        class Engine {
          // Calls ignite() once per frame, ignite(...) or Engine.ignite.
          /** Uses {@code ignite} and {@link #ignite} and `ignite`. */
          /// Uses `ignite` and [Engine#ignite] and this-ignite and a.ignite here.
          void ignite() {}
        }
        """);
  }

  @Test
  void otherDeclarationsWithTheSameNameAreIgnored() {
    HARNESS.assertClean("""
        class Engine {
          int ignite;
          // The ignite value.
          void ignite() {}
          // Takes a spark.
          void light(int spark) {}
          // The spark is lit.
          void spark() {}
        }
        """);
  }

  @Test
  void shortNamesStopWordsAndIgnoreAreSkipped() {
    String source = """
        class Engine {
          // Calls f, size and tick and ignite.
          void f() {}
          int size() {
            return 1;
          }
          void tick() {}
          void ignite() {}
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(1, findings.size());
    assertEquals("ignite", RuleHarness.covered(source, findings.getFirst()));
    HARNESS.options(Map.of("ignore", List.of("ignite"))).assertClean(source);
  }

  @Test
  void aFileWithoutMethodsIsClean() {
    HARNESS.assertClean("class A {\n  // Calls ignite.\n  int x;\n}\n");
  }
}
