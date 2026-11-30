/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.ProseText;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RepeatedWordRuleTest {

  private static final RepeatedWordRule RULE = new RepeatedWordRule();

  @Test
  void flagsADoubledWordAndFixesIt() {
    String src = "class A {\n  // This is the the end.\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(1, findings.size());
    Finding finding = findings.getFirst();
    assertEquals("the the", Lint.text(src, finding));
    assertEquals("repeated-word", finding.ruleId());
    assertEquals("The word 'the' is repeated.", finding.message());
    assertEquals("class A {\n  // This is the end.\n}\n", Lint.apply(src, findings));
  }

  @Test
  void ignoresLetterCaseAndKeepsTheFirstSpelling() {
    String src = "class A {\n  /** The the size. */\n  int size() { return 0; }\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(1, findings.size());
    assertEquals("The the", Lint.text(src, findings.getFirst()));
    assertEquals("class A {\n  /** The size. */\n  int size() { return 0; }\n}\n", Lint.apply(src, findings));
  }

  @Test
  void findsRepeatsAcrossLineBreaks() {
    String src = "class A {\n  /*\n   * Returns the\n   * the size.\n   */\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(1, findings.size());
    assertEquals("the\n   * the", Lint.text(src, findings.getFirst()));
    assertEquals("class A {\n  /*\n   * Returns the\n   * size.\n   */\n}\n".replace("the\n   * size", "the size"),
        Lint.apply(src, findings));
  }

  @Test
  void keepsTrailingPunctuationOfTheSecondWord() {
    String src = "class A {\n  // Close the the.\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals("the the", Lint.text(src, findings.getFirst()));
    assertEquals("class A {\n  // Close the.\n}\n", Lint.apply(src, findings));
  }

  @Test
  void reportsEveryPairInARun() {
    String src = "class A {\n  // Is is is wrong.\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(2, findings.size());
    assertEquals("class A {\n  // Is wrong.\n}\n", Lint.apply(src, findings));
  }

  @Test
  void allowsKnownValidPairsByDefault() {
    assertTrue(Lint.run(RULE, "class A {\n  // I know that that works and she had had enough.\n}\n").isEmpty());
  }

  @Test
  void allowOptionReplacesTheDefaultList() {
    String src = "class A {\n  // It is very very large, and that that is odd.\n}\n";
    List<Finding> findings = Lint.run(RULE, src, Map.of("allow", List.of("very very")));
    assertEquals(1, findings.size());
    assertEquals("that that", Lint.text(src, findings.getFirst()));
    assertTrue(Lint.run(RULE, src, Map.of("allow", List.of("very   VERY", "that that"))).isEmpty());
  }

  @Test
  void ignoresThingsThatAreNotPlainRepeats() {
    String[] samples = {
      "// Wait, wait for it.", "// The, the end.", "// Use 1 1 and 22 22.", "// Give a a name.",
      "// Hello hello_world.",
      "// The end. The beginning.", "// Value value2 value.", "// Both foo-bar foo-bar.", "// It was (the) the end.",
      "// the\n\n// the", "// x x",
    };
    for (String sample : samples) {
      assertTrue(Lint.run(RULE, "class A {\n  " + sample + "\n}\n").isEmpty(), sample);
    }
  }

  @Test
  void doesNotJoinWordsThatMarkupSeparates() {
    String src = "class A {\n  /** Use the {@code x} the best way. */\n}\n";
    assertTrue(Lint.run(RULE, src).isEmpty());
  }

  @Test
  void doesNotMergeParagraphs() {
    String src = "class A {\n  /**\n   * Ends with the\n   *\n   * the next paragraph.\n   */\n}\n";
    assertTrue(Lint.run(RULE, src).isEmpty());
  }

  @Test
  void offersNoFixWhenTheWordIsNotCopiedVerbatim() {
    String src = "the thx&e;";
    ProseText.Builder builder = ProseText.builder(ProseKind.JAVADOC_SUMMARY).append("the ", 0);
    builder.append('t', 4, 5).append('h', 5, 6).append('e', 6, 10);
    List<Prose> prose = List.of(builder.build());
    List<Finding> findings = Lint.runWithProse(RULE, src, prose);
    assertEquals(1, findings.size());
    assertNull(findings.getFirst().fix());
  }

  @Test
  void aFixCanBeAppliedWhenTheWordIsVerbatim() {
    List<Finding> findings = Lint.run(RULE, "// again again");
    assertNotNull(findings.getFirst().fix());
    assertEquals("// again", Lint.apply("// again again", findings));
  }

  @Test
  void metadataIsComplete() {
    assertEquals("repeated-word", RULE.meta().id());
    assertTrue(RULE.meta().option("allow").isPresent());
    assertTrue(RULE.meta().examples().stream().anyMatch(e -> e.compliant()));
    assertTrue(RULE.meta().examples().stream().anyMatch(e -> !e.compliant()));
  }
}
