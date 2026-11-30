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

import io.github.stringdotjar.jlint.api.DocStyle;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.LintSettings;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.ProseText;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SentenceCaseRuleTest {

  private static final SentenceCaseRule RULE = new SentenceCaseRule();

  private static List<Finding> doc(String text) {
    return Lint.run(RULE, "class A {\n  /** " + text + " */\n}\n");
  }

  @Test
  void flagsTheFirstWordOfASummaryAndFixesIt() {
    String src = "class A {\n  /** returns the size. */\n  int size() { return 0; }\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(1, findings.size());
    assertEquals("r", Lint.text(src, findings.getFirst()));
    assertEquals("A sentence should start with a capital letter.", findings.getFirst().message());
    assertEquals("class A {\n  /** Returns the size. */\n  int size() { return 0; }\n}\n", Lint.apply(src, findings));
  }

  @Test
  void flagsLaterSentences() {
    String src = "class A {\n  /** Returns it. the end! really? yes. Ok. */\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(3, findings.size());
    assertEquals("class A {\n  /** Returns it. The end! Really? Yes. Ok. */\n}\n", Lint.apply(src, findings));
    assertEquals("t", Lint.text(src, findings.get(0)));
    assertEquals("r", Lint.text(src, findings.get(1)));
    assertEquals("y", Lint.text(src, findings.get(2)));
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "Fine. iOS is nice.", "Fine. camelCase works.", "Fine. 3 items follow.", "Fine. \"quoted\" word.",
    "Fine. size() works.", "Fine. foo_bar works.", "Fine. a) first item.", "Fine... then more.",
    "See e.g. the docs.", "Use it, etc. and more.",
    "Ask Dr. smith about it.", "Use the U.S. units.", "Fine. x marks the spot.",
    "Fine. (see below) done.", "Fine. foo.bar works.", "Fine. --flag works.", "Fine. e.g. this.", "Fine. @param x.",
    "Fine. [link] text.",
  })
  void ignoresThingsThatAreNotSentenceStarts(String text) {
    assertTrue(doc(text).isEmpty(), text);
  }

  @Test
  void ignoresWordsThatTheFileUses() {
    String src = "class A {\n  int size;\n  /** size is cached. */\n  int get() { return size; }\n}\n";
    assertTrue(Lint.run(RULE, src).isEmpty());
    assertEquals(1, Lint.run(RULE, "class A {\n  /** size is cached. */\n}\n").size());
  }

  @Test
  void ignoresConfiguredWords() {
    String src = "class A {\n  /** npm is a tool. */\n}\n";
    assertEquals(1, Lint.run(RULE, src).size());
    assertTrue(Lint.run(RULE, src, Map.of("words", List.of("npm"))).isEmpty());
    LintSettings settings = new LintSettings(25, DocStyle.EITHER, "en-US", List.of("npm"), false);
    assertTrue(Lint.run(RULE, src, Map.of(), settings).isEmpty());
  }

  @Test
  void ignoresASentenceThatContinuesAfterInlineMarkup() {
    String src = "class A {\n  /**\n   * Summary here.\n   *\n   * {@code x} is a value.\n   */\n}\n";
    assertTrue(Lint.run(RULE, src).isEmpty());
    assertTrue(Lint.run(RULE, "class A {\n  /** Fine {@link Foo} is a value. */\n}\n").isEmpty());
  }

  @Test
  void defaultKindsAreSummaryAndBody() {
    String src = "class A {\n  // lower line comment.\n  /* lower block comment. */\n  /**\n   * Fine.\n   *\n"
        + "   * @param x the value.\n   */\n}\n";
    assertTrue(Lint.run(RULE, src).isEmpty());
    String body = "class A {\n  /**\n   * Fine.\n   *\n   * second paragraph here.\n   */\n}\n";
    assertEquals(1, Lint.run(RULE, body).size());
  }

  @Test
  void kindsOptionSelectsTheCheckedProse() {
    String src = "class A {\n  // lower line comment.\n  /* lower block comment. */\n  /**\n   * Fine.\n   *\n"
        + "   * @param x the value.\n   */\n}\n";
    assertEquals(1, Lint.run(RULE, src, Map.of("kinds", List.of("LINE_COMMENT"))).size());
    assertEquals(1, Lint.run(RULE, src, Map.of("kinds", List.of("block-comment"))).size());
    assertEquals(1, Lint.run(RULE, src, Map.of("kinds", List.of("TAG_DESCRIPTION"))).size());
    assertEquals(3, Lint.run(RULE, src, Map.of("kinds", List.of("LINE_COMMENT", "BLOCK_COMMENT", "TAG_DESCRIPTION",
        "NONSENSE"))).size());
    assertTrue(Lint.run(RULE, src, Map.of("kinds", List.of())).isEmpty());
  }

  @Test
  void consecutiveLineCommentsFormOneParagraph() {
    Map<String, Object> kinds = Map.of("kinds", List.of("LINE_COMMENT"));
    String continued = "class A {\n  // First part of the text\n  // continues here\n}\n";
    assertTrue(Lint.run(RULE, continued, kinds).isEmpty());
    String ended = "class A {\n  // The first sentence.\n  // second sentence.\n}\n";
    List<Finding> findings = Lint.run(RULE, ended, kinds);
    assertEquals(1, findings.size());
    assertEquals("s", Lint.text(ended, findings.getFirst()));
    String separate = "class A {\n  // first\n\n  // second\n}\n";
    assertEquals(2, Lint.run(RULE, separate, kinds).size());
    String alone = "class A {\n  int x; // trailing note\n}\n";
    assertEquals(1, Lint.run(RULE, alone, kinds).size());
  }

  @Test
  void offersNoFixWhenTheLetterIsNotCopiedVerbatim() {
    String src = "&l;ower text";
    ProseText.Builder builder = ProseText.builder(ProseKind.JAVADOC_SUMMARY).append('l', 0, 3);
    builder.append("ower text", 3);
    List<Prose> prose = List.of(builder.build());
    List<Finding> findings = Lint.runWithProse(RULE, src, prose);
    assertEquals(1, findings.size());
    assertNull(findings.getFirst().fix());
  }

  @Test
  void fixesCarryADescription() {
    Finding finding = doc("returns it.").getFirst();
    assertNotNull(finding.fix());
    assertEquals("Capitalize the first letter.", finding.fix().description());
  }

  @Test
  void metadataIsComplete() {
    assertEquals("sentence-case", RULE.meta().id());
    assertEquals(List.of("JAVADOC_SUMMARY", "JAVADOC_BODY"), RULE.meta().option("kinds").orElseThrow().defaultValue());
  }
}
