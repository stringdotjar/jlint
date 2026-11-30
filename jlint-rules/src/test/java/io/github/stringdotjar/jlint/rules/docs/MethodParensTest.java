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
  void reportsBareMethodNamesWithCuesInEveryCommentKind() {
    String source = """
        class Engine {
          // Calls ignite once per frame.
          void ignite() {}

          /** Stops the engine, see shutdown for details. */
          void shutdown() {}

          /// Runs refuel often, call refuel first.
          /* The refuel method. */
          void refuel() {}
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(2, findings.size());
    assertEquals("ignite", RuleHarness.covered(source, findings.get(0)));
    assertEquals("Write the method name as 'ignite()' with parentheses.", findings.get(0).message());
    assertEquals("refuel", RuleHarness.covered(source, findings.get(1)));
    List<Finding> all = HARNESS.options(Map.of("kinds", List.of("line", "block", "doc"))).lint(source);
    assertEquals(4, all.size());
  }

  @Test
  void trueCuesAreReported() {
    String source = """
        class Engine {
          void reset() {}
          void computeBounds() {}
          void step2() {}
          // call reset before reuse
          // see computeBounds for details
          // then step2 runs
          // the reset method is cheap
          // reset call is cheap
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(5, findings.size());
    assertEquals("reset", RuleHarness.covered(source, findings.get(0)));
    assertEquals("computeBounds", RuleHarness.covered(source, findings.get(1)));
    assertEquals("step2", RuleHarness.covered(source, findings.get(2)));
  }

  @Test
  void plainWordsWithoutCuesAreLeftAlone() {
    HARNESS.options(Map.of("kinds", List.of("line", "block", "doc"))).assertClean("""
        class Settings {
          /** Returns the project-wide settings of this builder. */
          Object settings() { return null; }
          /** The id of this provider, and this builder. */
          void builder() {}
          void provider() {}
          // the reset of the world
          void reset() {}
        }
        """);
  }

  @Test
  void writtenParenthesesAndCodeAreFine() {
    HARNESS.options(Map.of("kinds", List.of("line", "block", "doc"))).assertClean("""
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
          // Calls ignite here.
          void ignite() {}
          // Calls spark now.
          void light(int spark) {}
          // Calls spark here.
          void spark() {}
        }
        """);
  }

  @Test
  void shortNamesAndIgnoreAreSkipped() {
    String source = """
        class Engine {
          // Calls f, size and tick and call ignite.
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
