/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BannedPhrasesTest {

  private static final Map<String, String> PHRASES = new LinkedHashMap<>();

  static {
    PHRASES.put("simply", "It adds no information.");
    PHRASES.put("of course", "");
  }

  private static final RuleHarness HARNESS = RuleHarness.of(new BannedPhrases()).options(Map.of("phrases", PHRASES));

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new BannedPhrases(), Map.of("phrases", PHRASES));
  }

  @Test
  void doesNothingWithoutPhrases() {
    RuleHarness.of(new BannedPhrases()).assertClean("// Simply works.\nclass A {}\n");
  }

  @Test
  void reportsPhrasesInEveryCommentKind() {
    String source = """
        class A {
          // Simply reads.
          /* Of   course it works. */
          /** Simply returns. */
          /// SIMPLY writes.
          int a;
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(4, findings.size());
    assertEquals("Simply", RuleHarness.covered(source, findings.get(0)));
    assertEquals("Avoid 'Simply'. It adds no information.", findings.get(0).message());
    assertEquals("Of   course", RuleHarness.covered(source, findings.get(1)));
    assertEquals("Avoid 'Of course'.", findings.get(1).message());
    assertEquals("Simply", RuleHarness.covered(source, findings.get(2)));
    assertEquals("SIMPLY", RuleHarness.covered(source, findings.get(3)));
  }

  @Test
  void wordBoundariesAreRespected() {
    HARNESS.assertClean("class A {\n  // The simplyfied of coursework.\n  int a;\n}\n");
  }

  @Test
  void kindsLimitTheCheckedComments() {
    String source = "class A {\n  // Simply a.\n  /* Simply b. */\n  /** Simply c. */\n  int a;\n}\n";
    assertEquals(1, HARNESS.options(Map.of("phrases", PHRASES, "kinds", List.of("line"))).lint(source).size());
    assertEquals(1, HARNESS.options(Map.of("phrases", PHRASES, "kinds", List.of("block"))).lint(source).size());
    assertEquals(1, HARNESS.options(Map.of("phrases", PHRASES, "kinds", List.of("doc"))).lint(source).size());
    assertEquals(3, HARNESS.lint(source).size());
  }

  @Test
  void blankPhrasesAreIgnoredAndBadOptionsRejected() {
    RuleHarness.of(new BannedPhrases()).options(Map.of("phrases", Map.of(" ", "x"))).assertClean("class A {}\n");
    assertThrows(IllegalStateException.class,
        () -> RuleHarness.of(new BannedPhrases()).options(Map.of("phrases", "simply")).lint("class A {}\n"));
  }
}
