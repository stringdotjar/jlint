/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.ProseText;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class SpansTest {

  @Test
  void verbatimComparesTheMappedSource() {
    ProseText prose = ProseText.of(ProseKind.LINE_COMMENT, "hello", 3);
    String source = "// hello";
    assertTrue(Spans.verbatim(source, prose, 0, 5));
    assertTrue(Spans.verbatim(source, prose, 1, 3));
    assertFalse(Spans.verbatim(source, prose, 2, 2));
    assertFalse(Spans.verbatim("// jello", prose, 0, 5));
    assertFalse(Spans.verbatim("// hel", prose, 0, 5));
  }

  @Test
  void blankGapAcceptsOnlyBlanksAndCommentDecoration() {
    assertTrue(Spans.blankGap("a \n * b", 1, 6));
    assertTrue(Spans.blankGap("a\n// b", 1, 5));
    assertTrue(Spans.blankGap("ab", 1, 1));
    assertFalse(Spans.blankGap("a{@code x}b", 1, 10));
    assertFalse(Spans.blankGap("a b", 2, 1));
    assertFalse(Spans.blankGap("a b", 1, 99));
  }

  @Test
  void countsLineBreaks() {
    assertEquals(2, Spans.lineBreaks("a\nb\nc", 0, 5));
    assertEquals(0, Spans.lineBreaks("a\nb\nc", 2, 3));
  }

  @Test
  void markupBeforeSeesInlineCodeButNotTheCommentStart() {
    String inline = "/** {@code x} is */";
    assertTrue(Spans.markupBefore(inline, inline.indexOf("is")));
    String tick = "/// `x` is";
    assertTrue(Spans.markupBefore(tick, tick.indexOf("is")));
    String html = "/** <p>is */";
    assertTrue(Spans.markupBefore(html, html.indexOf("is")));
    String link = "/** [x] is */";
    assertTrue(Spans.markupBefore(link, link.indexOf("is")));
    String code = "}\n/** is it */";
    assertFalse(Spans.markupBefore(code, code.indexOf("is")));
    String line = "int x = f(); }\n// is it";
    assertFalse(Spans.markupBefore(line, line.indexOf("is")));
    String block = "int x; /* is it */";
    assertFalse(Spans.markupBefore(block, block.indexOf("is")));
    String text = "/**\n * Fine. is\n */";
    assertFalse(Spans.markupBefore(text, text.indexOf("is")));
    assertFalse(Spans.markupBefore("is", 0));
    assertFalse(Spans.markupBefore("  is", 2));
  }

  @Test
  void continuesOnlyForNeighboringLineComments() {
    String source = "// one\n// two\n\n// three\nint x; // four\n";
    ProseText one = ProseText.of(ProseKind.LINE_COMMENT, "one", 3);
    ProseText two = ProseText.of(ProseKind.LINE_COMMENT, "two", 10);
    ProseText three = ProseText.of(ProseKind.LINE_COMMENT, "three", 18);
    ProseText block = ProseText.of(ProseKind.BLOCK_COMMENT, "two", 10);
    assertTrue(Spans.continues(source, one, two));
    assertFalse(Spans.continues(source, two, three));
    assertFalse(Spans.continues(source, one, block));
    assertFalse(Spans.continues(source, block, two));
  }

  @Test
  void parsesProseKindNames() {
    assertEquals(EnumSet.of(ProseKind.LINE_COMMENT, ProseKind.JAVADOC_BODY),
        Spans.kinds(List.of(" line_comment ", "javadoc-body", "nope")));
    assertTrue(Spans.kinds(List.of()).isEmpty());
  }
}
