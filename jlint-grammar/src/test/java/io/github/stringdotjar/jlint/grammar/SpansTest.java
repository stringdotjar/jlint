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
    String html = "/** <b>x</b> is */";
    assertTrue(Spans.markupBefore(html, html.indexOf("is")));
    String paragraph = "/** <p>is */";
    assertFalse(Spans.markupBefore(paragraph, paragraph.indexOf("is")));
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

  @Test
  void insideInlineSeesOpenTagsAndLinks() {
    String tag = "/** See {@link Foo#bar the thing} now */";
    assertTrue(Spans.insideInline(tag, tag.indexOf("the thing")));
    assertFalse(Spans.insideInline(tag, tag.indexOf("now")));
    String link = "/// See [the list] now";
    assertTrue(Spans.insideInline(link, link.indexOf("the list")));
    assertFalse(Spans.insideInline(link, link.indexOf("now")));
    assertFalse(Spans.insideInline("a\nb", 2));
  }

  @Test
  void listItemStartRecognizesMarkdownMarkers() {
    assertTrue(Spans.listItemStart("/// - item", 6));
    assertTrue(Spans.listItemStart("/// * item", 6));
    assertTrue(Spans.listItemStart("/// 12. item", 8));
    assertTrue(Spans.listItemStart("/// 3) item", 7));
    assertFalse(Spans.listItemStart("/// item", 4));
    assertFalse(Spans.listItemStart("/// 12 item", 7));
    assertFalse(Spans.listItemStart("/// - and item", 10));
  }

  @Test
  void fragmentBlockFindsListsHeadingsAndCells() {
    String html = "/**\n * Text here.\n * <ul>\n *   <li>an item\n * </ul>\n */";
    assertTrue(Spans.fragmentBlock(html, html.indexOf("item")));
    String closed = "/**\n * <ul>\n *   <li>an item</li>\n * </ul>\n * Plain text\n */";
    assertFalse(Spans.fragmentBlock(closed, closed.indexOf("text")));
    String heading = "/**\n * <h2>Usage</h2>\n */";
    assertTrue(Spans.fragmentBlock(heading, heading.indexOf("Usage")));
    String paragraph = "/**\n * <p>Plain text\n */";
    assertFalse(Spans.fragmentBlock(paragraph, paragraph.indexOf("text")));
    String markdown = "/// Intro.\n///\n/// - one\n/// - two";
    assertTrue(Spans.fragmentBlock(markdown, markdown.indexOf("two")));
    assertFalse(Spans.fragmentBlock(markdown, markdown.indexOf("Intro")));
    String quote = "/// > quoted text";
    assertTrue(Spans.fragmentBlock(quote, quote.indexOf("text")));
    String table = "/// | a | b |";
    assertTrue(Spans.fragmentBlock(table, table.indexOf("b")));
  }

  @Test
  void trailingCommentNeedsCodeBeforeIt() {
    String code = "int a; // note";
    assertTrue(Spans.trailingComment(code, code.indexOf("note")));
    String own = "  // note";
    assertFalse(Spans.trailingComment(own, own.indexOf("note")));
    String block = " * note";
    assertFalse(Spans.trailingComment(block, block.indexOf("note")));
  }

  @Test
  void markupAfterSeesInlineCodeAndLinks() {
    assertTrue(Spans.markupAfter("of {@code x}", 2));
    assertTrue(Spans.markupAfter("of <code>x</code>", 2));
    assertTrue(Spans.markupAfter("of `x`", 2));
    assertTrue(Spans.markupAfter("of\n * [x]", 2));
    assertFalse(Spans.markupAfter("of <p>x", 2));
    assertFalse(Spans.markupAfter("of {x}", 2));
    assertFalse(Spans.markupAfter("of */", 2));
    assertFalse(Spans.markupAfter("of", 2));
  }
}
