/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.ProseText;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DoubleSpaceRuleTest {

  private static final DoubleSpaceRule RULE = new DoubleSpaceRule();

  @Test
  void flagsTwoSpacesAndCollapsesThem() {
    String src = "class A {\n  /** Returns the  size. */\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(1, findings.size());
    assertEquals("  ", Lint.text(src, findings.getFirst()));
    assertEquals("Use a single space instead of 2 spaces.", findings.getFirst().message());
    assertEquals("class A {\n  /** Returns the size. */\n}\n", Lint.apply(src, findings));
  }

  @Test
  void flagsLongerRunsAndSeveralRuns() {
    String src = "class A {\n  // One   two  three.\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(2, findings.size());
    assertEquals("Use a single space instead of 3 spaces.", findings.getFirst().message());
    assertEquals("class A {\n  // One two three.\n}\n", Lint.apply(src, findings));
  }

  @Test
  void ignoresIndentationAndTrailingSpaces() {
    List<Prose> prose = List.of(ProseText.of(ProseKind.JAVADOC_BODY, "    indented text  ", 0));
    assertTrue(Lint.runWithProse(RULE, "    indented text  ", prose).isEmpty());
  }

  @Test
  void ignoresSpacesThatAreReallyLineBreaks() {
    String src = "foo \n * bar";
    ProseText.Builder builder = ProseText.builder(ProseKind.JAVADOC_BODY).append("foo ", 0);
    builder.append(' ', 4, 8).append("bar", 8);
    assertEquals("foo  bar", builder.build().text());
    assertTrue(Lint.runWithProse(RULE, src, List.of(builder.build())).isEmpty());
  }

  @Test
  void ignoresGapsWhereMarkupWasRemoved() {
    assertTrue(Lint.run(RULE, "class A {\n  /** Use {@code x} here. */\n}\n").isEmpty());
  }

  @Test
  void afterPeriodOptionAcceptsExactlyTwoSpaces() {
    String src = "class A {\n  // One.  Two.   Three!  Four?\n}\n";
    assertEquals(3, Lint.run(RULE, src).size());
    List<Finding> findings = Lint.run(RULE, src, Map.of("allow-after-period", true));
    assertEquals(1, findings.size());
    assertEquals("Use a single space instead of 3 spaces.", findings.getFirst().message());
  }

  @Test
  void metadataIsComplete() {
    assertEquals("double-space", RULE.meta().id());
    assertEquals(false, RULE.meta().option("allow-after-period").orElseThrow().defaultValue());
  }
}
