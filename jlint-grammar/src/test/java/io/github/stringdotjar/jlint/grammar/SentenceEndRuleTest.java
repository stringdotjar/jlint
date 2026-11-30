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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SentenceEndRuleTest {

  private static final SentenceEndRule RULE = new SentenceEndRule();

  private static List<Finding> doc(String text) {
    return Lint.run(RULE, "class A {\n  /** " + text + " */\n}\n");
  }

  @Test
  void flagsASummaryWithoutAPeriodAndAppendsOne() {
    String src = "class A {\n  /** Returns the size of the queue */\n  int size() { return 0; }\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(1, findings.size());
    Finding finding = findings.getFirst();
    assertEquals("queue", Lint.text(src, finding));
    assertEquals("The text should end with a period, question mark or exclamation mark.", finding.message());
    assertEquals("Add a period.", finding.fix().description());
    assertEquals("class A {\n  /** Returns the size of the queue. */\n  int size() { return 0; }\n}\n",
        Lint.apply(src, findings));
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "Returns the size of the queue.", "Is it really empty?", "Never call this method!", "Returns a thing (see below.)",
    "Returns the \"quoted value.\"", "Value holder", "See https://example.com/docs", "Open src/main/Foo.java",
    "Use the old way...", "Do 1 2 3", "- - -", "Two words",
  })
  void acceptsTerminatedOrShortOrLinkLikeText(String text) {
    assertTrue(doc(text).isEmpty(), text);
  }

  @Test
  void aColonIsAcceptedInTheBodyButNotInTheSummary() {
    String body = "class A {\n  /**\n   * Returns values.\n   *\n   * The values are:\n   */\n}\n";
    assertTrue(Lint.run(RULE, body).isEmpty());
    assertEquals(1, doc("Returns the following values:").size());
  }

  @Test
  void bodyParagraphsAreChecked() {
    String src = "class A {\n  /**\n   * Summary is fine.\n   *\n   * <p>The second paragraph has no end\n   */\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(1, findings.size());
    assertEquals("end", Lint.text(src, findings.getFirst()));
    assertEquals(src.replace("no end\n", "no end.\n"), Lint.apply(src, findings));
  }

  @Test
  void closingBracketsAreSkippedBeforeLookingForThePunctuation() {
    assertEquals(1, doc("Returns a thing (see below)").size());
    assertEquals("class A {\n  /** Returns a thing (see below). */\n}\n",
        Lint.apply("class A {\n  /** Returns a thing (see below) */\n}\n",
            Lint.run(RULE, "class A {\n  /** Returns a thing (see below) */\n}\n")));
  }

  @Test
  void minWordsOptionControlsWhichFragmentsCount() {
    assertTrue(doc("Value holder").isEmpty());
    assertEquals(1, Lint.run(RULE, "class A {\n  /** Value holder */\n}\n", Map.of("min-words", 2)).size());
    assertTrue(Lint.run(RULE, "class A {\n  /** Value holder */\n}\n", Map.of("min-words", 3)).isEmpty());
    assertEquals(1, Lint.run(RULE, "class A {\n  /** Value */\n}\n", Map.of("min-words", 0)).size());
  }

  @Test
  void kindsOptionSelectsTheCheckedProse() {
    String src = "class A {\n  // This is a note\n  /* This is a block note */\n  /**\n   * Fine.\n   *\n"
        + "   * @param x the value of x\n   * @see Foo bar baz qux\n   */\n}\n";
    assertTrue(Lint.run(RULE, src).isEmpty());
    assertEquals(1, Lint.run(RULE, src, Map.of("kinds", List.of("LINE_COMMENT"))).size());
    assertEquals(1, Lint.run(RULE, src, Map.of("kinds", List.of("BLOCK_COMMENT"))).size());
    assertEquals(1, Lint.run(RULE, src, Map.of("kinds", List.of("TAG_DESCRIPTION"))).size());
  }

  @Test
  void onlyTheLastLineOfALineCommentRunIsChecked() {
    Map<String, Object> kinds = Map.of("kinds", List.of("LINE_COMMENT"));
    String src = "class A {\n  // This sentence goes on\n  // and ends here\n}\n";
    List<Finding> findings = Lint.run(RULE, src, kinds);
    assertEquals(1, findings.size());
    assertEquals("here", Lint.text(src, findings.getFirst()));
  }

  @Test
  void offersNoFixWhenTheNextCharacterIsNotBlank() {
    String src = "class A {\n  /** Returns the size{@code x} */\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(1, findings.size());
    assertNull(findings.getFirst().fix());
    assertNotNull(doc("Returns the size").getFirst().fix());
  }

  @Test
  void blockCommentEndsAreSafeInsertionPoints() {
    String src = "class A {\n  /** Returns the size*/\n}\n";
    assertEquals("class A {\n  /** Returns the size.*/\n}\n", Lint.apply(src, Lint.run(RULE, src)));
  }

  @Test
  void offersNoFixWhenTheLastCharacterIsNotVerbatim() {
    String src = "Returns the siz&e;";
    ProseText.Builder builder = ProseText.builder(ProseKind.JAVADOC_SUMMARY).append("Returns the siz", 0);
    builder.append('e', 15, 18);
    List<Prose> prose = List.of(builder.build());
    List<Finding> findings = Lint.runWithProse(RULE, src, prose);
    assertEquals(1, findings.size());
    assertNull(findings.getFirst().fix());
  }

  @Test
  void blankOrPunctuationOnlyProseIsIgnored() {
    List<Prose> prose = List.of(ProseText.of(ProseKind.JAVADOC_SUMMARY, "   ", 0),
        ProseText.of(ProseKind.JAVADOC_SUMMARY, "((( ))) )))", 0),
        ProseText.of(ProseKind.JAVADOC_SUMMARY, "one two three )", 0));
    assertTrue(Lint.runWithProse(RULE, "one two three )", prose).isEmpty());
  }

  @Test
  void metadataIsComplete() {
    assertEquals("sentence-end", RULE.meta().id());
    assertEquals(3, RULE.meta().option("min-words").orElseThrow().defaultValue());
  }
}
