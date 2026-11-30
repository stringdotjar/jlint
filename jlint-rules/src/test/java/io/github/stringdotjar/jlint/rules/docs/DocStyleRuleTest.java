/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DocStyleRuleTest {

  private static final RuleHarness CLASSIC = RuleHarness.of(new DocStyleRule()).options(Map.of("style", "classic"));
  private static final RuleHarness MARKDOWN = RuleHarness.of(new DocStyleRule()).options(Map.of("style", "markdown"));

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new DocStyleRule(), Map.of("style", "classic"));
  }

  @Test
  void inheritWithTheDefaultSettingReportsNothing() {
    RuleHarness harness = RuleHarness.of(new DocStyleRule());
    harness.assertClean("/// A.\nclass A {}\n\n/** B. */\nclass B {}\n");
  }

  @Test
  void eitherReportsNothing() {
    RuleHarness.of(new DocStyleRule()).options(Map.of("style", "either"))
        .assertClean("/// A.\nclass A {}\n\n/** B. */\nclass B {}\n");
  }

  @Test
  void markdownCommentsAreConvertedToClassic() {
    String source = "/// Adds numbers.\n///\n/// @param a the value\nclass A {}\n";
    List<Finding> findings = CLASSIC.lint(source);
    assertEquals(1, findings.size());
    assertEquals("/// Adds numbers.", RuleHarness.covered(source, findings.getFirst()));
    CLASSIC.assertFix(source, "/**\n * Adds numbers.\n *\n * @param a the value\n */\nclass A {}\n");
    CLASSIC.assertClean("/** Classic. */\nclass B {}\n");
  }

  @Test
  void classicCommentsAreConvertedToMarkdown() {
    String source = "/**\n * Adds {@code x} numbers.\n */\nclass A {}\n";
    List<Finding> findings = MARKDOWN.lint(source);
    assertEquals(1, findings.size());
    assertEquals("/**", RuleHarness.covered(source, findings.getFirst()));
    MARKDOWN.assertFix(source, "/// Adds `x` numbers.\nclass A {}\n");
    MARKDOWN.assertClean("/// Markdown.\nclass B {}\n");
  }

  @Test
  void singleLineCommentsCoverTheWholeComment() {
    String source = "/** Adds {@code x}. */\nclass A {}\n";
    List<Finding> findings = MARKDOWN.lint(source);
    assertEquals(1, findings.size());
    assertEquals("/** Adds {@code x}. */", RuleHarness.covered(source, findings.getFirst()));
  }

  @Test
  void anUnconvertibleCommentGetsAReasonAndNoFix() {
    String source = "/**\n * <h2>Title</h2>\n * Text.\n */\nclass A {}\n";
    List<Finding> findings = MARKDOWN.lint(source);
    assertEquals(1, findings.size());
    assertTrue(findings.getFirst().message().contains("cannot be converted automatically"), findings.toString());
    assertEquals(null, findings.getFirst().fix());
    assertEquals(source, MARKDOWN.fix(source));
  }

  @Test
  void markdownIsNotRequiredBelowJava23() {
    MARKDOWN.release(21).assertClean("/** Classic. */\nclass A {}\n");
  }
}
