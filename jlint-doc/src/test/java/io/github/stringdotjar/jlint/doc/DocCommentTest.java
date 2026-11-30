/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import static io.github.stringdotjar.jlint.doc.TestSupport.assertOffsets;
import static io.github.stringdotjar.jlint.doc.TestSupport.doc;
import static io.github.stringdotjar.jlint.doc.TestSupport.first;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.CommentKind;
import io.github.stringdotjar.jlint.api.SourceComment;
import java.util.List;
import org.junit.jupiter.api.Test;

class DocCommentTest {

  private static String slice(DocComment d, Span s) {
    return d.slice(s);
  }

  @Test
  void stripsClassicSyntaxWithExactOffsets() {
    String src = "class A {\n  /**\n   * Hello world.\n   *\n   * @return nothing\n   */\n  void f() {}\n}";
    DocComment d = doc(src);
    assertFalse(d.markdown());
    assertEquals("\n Hello world.\n\n @return nothing\n", d.content());
    assertOffsets(d, src);
    assertEquals("Hello world.", slice(d, d.description()));
    assertEquals("Hello world.", slice(d, d.summary()));
  }

  @Test
  void singleLineClassicComment() {
    String src = "/** Short one. */";
    DocComment d = doc(src);
    assertEquals(" Short one. ", d.content());
    assertOffsets(d, src);
    assertEquals("Short one.", slice(d, d.summary()));
  }

  @Test
  void classicWithoutLeadingStarsKeepsText() {
    String src = "/**\n   Hello there.\n   More text\n*/";
    DocComment d = doc(src);
    assertOffsets(d, src);
    assertEquals("Hello there.", slice(d, d.summary()));
  }

  @Test
  void extraStarsAreStripped() {
    String src = "/***\n ** Title.\n ***/";
    DocComment d = doc(src);
    assertOffsets(d, src);
    assertEquals("Title.", slice(d, d.summary()));
  }

  @Test
  void crlfLineEndings() {
    String src = "/**\r\n * One.\r\n * Two.\r\n */";
    DocComment d = doc(src);
    assertEquals("\n One.\n Two.\n", d.content());
    assertOffsets(d, src);
  }

  @Test
  void unterminatedComment() {
    String src = "/** Dangling text";
    DocComment d = doc(src);
    assertEquals(" Dangling text", d.content());
    assertEquals("Dangling text", slice(d, d.summary()));
  }

  @Test
  void emptyComment() {
    DocComment d = doc("/***/");
    assertTrue(d.description().isEmpty());
    assertNull(d.summary());
    assertTrue(d.prose().isEmpty());
    assertTrue(d.tags().isEmpty());
  }

  @Test
  void stripsMarkdownSyntaxAndCommonIndent() {
    String src = "class A {\n  /// Hello world.\n  ///\n  ///     indented\n  /// @return nothing\n  void f() {}\n}";
    DocComment d = doc(src);
    assertTrue(d.markdown());
    assertEquals("Hello world.\n\n    indented\n@return nothing", d.content());
    assertOffsets(d, src);
    assertEquals("Hello world.", slice(d, d.summary()));
    assertEquals(1, d.tags().size());
  }

  @Test
  void markdownWithoutSpaceAfterSlashes() {
    String src = "///Hello.\n///World.";
    DocComment d = doc(src);
    assertEquals("Hello.\nWorld.", d.content());
    assertOffsets(d, src);
  }

  @Test
  void markdownCrlf() {
    String src = "/// One.\r\n/// Two.";
    DocComment d = doc(src);
    assertEquals("One.\nTwo.", d.content());
    assertOffsets(d, src);
  }

  @Test
  void summaryEndsAtPeriodFollowedBySpace() {
    DocComment d = doc("/** First one. Second one. */");
    assertEquals("First one.", slice(d, d.summary()));
    assertEquals(List.of("First one.", "Second one."), proseTexts(d));
  }

  @Test
  void summaryIgnoresAbbreviations() {
    assertEquals("Use a list, e.g. an array list, to store.", slice(doc("/** Use a list, e.g. an array list, to store. Next. */"), summaryOf("/** Use a list, e.g. an array list, to store. Next. */")));
    DocComment d = doc("/** Compare a vs. b here. Then more. */");
    assertEquals("Compare a vs. b here.", slice(d, d.summary()));
    DocComment e = doc("/** That is, i.e. this. Done. */");
    assertEquals("That is, i.e. this.", slice(e, e.summary()));
  }

  private static Span summaryOf(String src) {
    return doc(src).summary();
  }

  @Test
  void summaryIgnoresPeriodsInsideCode() {
    DocComment d = doc("/** Calls {@code a. b} then stops. More. */");
    assertEquals("Calls {@code a. b} then stops.", slice(d, d.summary()));
    DocComment m = doc("/// Calls `a. b` then stops. More.");
    assertEquals("Calls `a. b` then stops.", slice(m, m.summary()));
  }

  @Test
  void summaryWithoutPeriodEndsAtParagraph() {
    DocComment d = doc("/**\n * No period here\n *\n * Second paragraph.\n */");
    assertEquals("No period here", slice(d, d.summary()));
    assertEquals(List.of("No period here", "Second paragraph."), proseTexts(d));
  }

  @Test
  void summaryWithoutPeriodEndsAtBlockTag() {
    DocComment d = doc("/**\n * No period here\n * @return x\n */");
    assertEquals("No period here", slice(d, d.summary()));
  }

  @Test
  void summaryEndsAtParagraphTag() {
    DocComment d = doc("/** Intro line<p>Next paragraph. */");
    assertEquals("Intro line", slice(d, d.summary()));
  }

  @Test
  void periodWithoutFollowingSpaceDoesNotEndSummary() {
    DocComment d = doc("/** Version 1.5 is out. Next. */");
    assertEquals("Version 1.5 is out.", slice(d, d.summary()));
  }

  @Test
  void periodAtEndOfLineEndsSummary() {
    DocComment d = doc("/**\n * Ends here.\n * More.\n */");
    assertEquals("Ends here.", slice(d, d.summary()));
  }

  @Test
  void descriptionExcludesTags() {
    DocComment d = doc("/**\n * Text.\n *\n * @param x the x\n */");
    assertEquals("Text.", slice(d, d.description()));
  }

  @Test
  void descriptionOnlyTags() {
    DocComment d = doc("/** @return a value */");
    assertTrue(d.description().isEmpty());
    assertNull(d.summary());
    assertEquals(1, d.tags().size());
  }

  @Test
  void paramTag() {
    String src = "/**\n * Text.\n * @param name the name of it\n *     continued here\n */";
    DocComment d = doc(src);
    BlockTag t = d.tags().get(0);
    assertEquals("param", t.name());
    assertEquals("name", t.argument());
    assertEquals("@param name the name of it\n *     continued here", slice(d, t.span()));
    assertEquals("param", slice(d, t.nameSpan()));
    assertEquals("name", slice(d, t.argumentSpan()));
    assertEquals("the name of it\n *     continued here", slice(d, t.description()));
  }

  @Test
  void typeParameterTag() {
    DocComment d = doc("/** @param <T> the type */");
    BlockTag t = d.tags().get(0);
    assertEquals("<T>", t.argument());
    assertEquals("the type", slice(d, t.description()));
  }

  @Test
  void returnTagHasNoArgument() {
    DocComment d = doc("/** @return the thing */");
    BlockTag t = d.tags().get(0);
    assertEquals("return", t.name());
    assertNull(t.argument());
    assertNull(t.argumentSpan());
    assertEquals("the thing", slice(d, t.description()));
  }

  @Test
  void throwsAndExceptionTags() {
    DocComment d = doc("/**\n * @throws java.io.IOException if it breaks\n * @exception IllegalStateException when bad\n */");
    assertEquals(2, d.tags().size());
    assertEquals("throws", d.tags().get(0).name());
    assertEquals("java.io.IOException", d.tags().get(0).argument());
    assertEquals("if it breaks", slice(d, d.tags().get(0).description()));
    assertEquals("exception", d.tags().get(1).name());
    assertEquals("IllegalStateException", d.tags().get(1).argument());
  }

  @Test
  void tagWithoutDescriptionOrArgument() {
    DocComment d = doc("/**\n * @param\n * @deprecated\n */");
    assertNull(d.tags().get(0).argument());
    assertTrue(d.tags().get(0).description().isEmpty());
    assertEquals("deprecated", d.tags().get(1).name());
    assertTrue(d.tags().get(1).description().isEmpty());
  }

  @Test
  void simpleTags() {
    DocComment d = doc("/**\n * @since 1.2\n * @author Jane\n * @deprecated use other\n * @version 3\n */");
    assertEquals(List.of("since", "author", "deprecated", "version"), d.tags().stream().map(BlockTag::name).toList());
    assertEquals("1.2", slice(d, d.tags().get(0).description()));
    assertEquals("use other", slice(d, d.tags().get(2).description()));
  }

  @Test
  void unknownTagsAreKeptGenerically() {
    DocComment d = doc("/**\n * @implNote careful here\n * @custom.tag:x some words\n */");
    assertEquals("implNote", d.tags().get(0).name());
    assertEquals("careful here", slice(d, d.tags().get(0).description()));
    assertEquals("custom.tag:x", d.tags().get(1).name());
    assertNull(d.tags().get(1).argument());
  }

  @Test
  void seeTagForms() {
    DocComment d = doc("/**\n * @see Foo#bar(int, String) the label\n * @see \"A Book\"\n * @see <a href=\"x\">site</a>\n */");
    assertEquals("Foo#bar(int, String)", d.tags().get(0).argument());
    assertEquals("the label", slice(d, d.tags().get(0).description()));
    assertEquals("\"A Book\"", d.tags().get(1).argument());
    assertEquals("<a href=\"x\">site</a>", d.tags().get(2).argument());
    assertEquals(1, d.links().size());
    assertEquals(LinkKind.SEE, d.links().get(0).kind());
    assertEquals("Foo#bar(int, String)", d.links().get(0).target());
  }

  @Test
  void atSignInsideTextIsNotATag() {
    DocComment d = doc("/**\n * Mail me at a@b.c today.\n * Use {@code\n * @Override} here.\n */");
    assertTrue(d.tags().isEmpty());
  }

  @Test
  void tagInsidePreIsNotATag() {
    DocComment d = doc("/**\n * Example:\n * <pre>\n * @Override\n * void f() {}\n * </pre>\n * @return x\n */");
    assertEquals(1, d.tags().size());
    assertEquals("return", d.tags().get(0).name());
  }

  @Test
  void tagInsideMarkdownFenceIsNotATag() {
    DocComment d = doc("/// Example:\n/// ```java\n/// @Override\n/// void f() {}\n/// ```\n/// @return x");
    assertEquals(1, d.tags().size());
    assertEquals("return", d.tags().get(0).name());
  }

  @Test
  void blockTagsWorkInMarkdown() {
    DocComment d = doc("/// Does it.\n///\n/// @param x the x\n/// @return y");
    assertEquals(List.of("param", "return"), d.tags().stream().map(BlockTag::name).toList());
    assertEquals("x", d.tags().get(0).argument());
  }

  @Test
  void inlineTagsAreListed() {
    String src = "/** Use {@code x} and {@link Foo bar} or {@literal <b>} and {@value #LIMIT}. */";
    DocComment d = doc(src);
    assertEquals(List.of("code", "link", "literal", "value"), d.inlineTags().stream().map(InlineTag::name).toList());
    InlineTag code = d.inlineTags().get(0);
    assertEquals("{@code x}", slice(d, code.span()));
    assertEquals("x", slice(d, code.content()));
    assertEquals("Foo bar", slice(d, d.inlineTags().get(1).content()));
  }

  @Test
  void nestedBracesStayInsideOneTag() {
    String src = "/** Code {@code if (a) { b(); } else { c(); }} done. */";
    DocComment d = doc(src);
    assertEquals(1, d.inlineTags().size());
    assertEquals("if (a) { b(); } else { c(); }", slice(d, d.inlineTags().get(0).content()));
  }

  @Test
  void multilineInlineTag() {
    String src = "/**\n * See {@code\n * a\n * b} now.\n */";
    DocComment d = doc(src);
    assertEquals(1, d.inlineTags().size());
    assertEquals("a\n * b", slice(d, d.inlineTags().get(0).content()));
  }

  @Test
  void unclosedInlineTagIsText() {
    DocComment d = doc("/** Broken {@code x here. */");
    assertTrue(d.inlineTags().isEmpty());
  }

  @Test
  void snippetTagIsCode() {
    DocComment d = doc("/**\n * Demo:\n * {@snippet :\n *   int x = 1;\n * }\n */");
    assertEquals(List.of("snippet"), d.inlineTags().stream().map(InlineTag::name).toList());
    assertEquals(1, d.codeRanges().size());
  }

  @Test
  void inlineTagsInsideTagDescription() {
    DocComment d = doc("/** @param x see {@link Foo} */");
    assertEquals(1, d.inlineTags().size());
    assertEquals("Foo", d.links().get(0).target());
  }

  @Test
  void inlineTagsInsidePreAreStillFound() {
    DocComment d = doc("/**\n * <pre>\n * call {@link Foo#bar()} here\n * </pre>\n */");
    assertEquals(1, d.links().size());
    assertEquals("Foo#bar()", d.links().get(0).target());
  }

  @Test
  void classicLinksAreCollected() {
    String src = "/** See {@link java.util.List}, {@link Map.Entry key}, {@linkplain #size() the size} and "
        + "{@link Foo#bar(int, String)}. */";
    DocComment d = doc(src);
    List<LinkRef> links = d.links();
    assertEquals(4, links.size());
    assertEquals(LinkKind.INLINE_LINK, links.get(0).kind());
    assertEquals("java.util.List", links.get(0).target());
    assertEquals("java.util.List", slice(d, links.get(0).span()));
    assertTrue(links.get(0).qualified());
    assertNull(links.get(0).label());
    assertEquals("Map.Entry", links.get(1).target());
    assertFalse(links.get(1).qualified());
    assertEquals("key", links.get(1).label());
    assertEquals("key", slice(d, links.get(1).labelSpan()));
    assertEquals(LinkKind.INLINE_LINKPLAIN, links.get(2).kind());
    assertEquals("#size()", links.get(2).target());
    assertFalse(links.get(2).qualified());
    assertEquals("the size", links.get(2).label());
    assertEquals("Foo#bar(int, String)", links.get(3).target());
    assertEquals("Foo", links.get(3).type());
    assertEquals("bar(int, String)", links.get(3).member());
    assertEquals("bar", links.get(3).simpleName());
  }

  @Test
  void markdownReferenceLinks() {
    String src = "/// See [String], [java.util.List], [Foo#bar(int)], [the list][java.util.List] and [#size()].";
    DocComment d = doc(src);
    List<LinkRef> links = d.links();
    assertEquals(
        List.of("String", "java.util.List", "Foo#bar(int)", "java.util.List", "#size()"),
        links.stream().map(LinkRef::target).toList());
    assertFalse(links.get(0).qualified());
    assertTrue(links.get(1).qualified());
    assertFalse(links.get(2).qualified());
    assertEquals("the list", links.get(3).label());
    assertEquals(LinkKind.MARKDOWN, links.get(3).kind());
    assertEquals("java.util.List", slice(d, links.get(3).span()));
    assertEquals("", links.get(4).type());
    assertEquals("size", links.get(4).simpleName());
  }

  @Test
  void markdownBracketsThatAreNotJavaReferences() {
    DocComment d = doc("/// Value [x] and [sic] and [see above] and [1] and [text](http://a.b/c) and [Foo]: def.");
    assertTrue(d.links().isEmpty());
  }

  @Test
  void markdownCollapsedAndInlineLinks() {
    DocComment d = doc("/// A [Foo][] and [label](https://example.org/x_y).");
    assertEquals(1, d.links().size());
    assertEquals("Foo", d.links().get(0).target());
  }

  @Test
  void moduleQualifiedLink() {
    DocComment d = doc("/** {@link java.base/java.lang.String} */");
    LinkRef l = d.links().get(0);
    assertTrue(l.qualified());
    assertEquals("java.lang.String", l.type());
    assertEquals("String", l.simpleName());
  }

  @Test
  void linkRefAccessorsForBareMember() {
    LinkRef l = new LinkRef(LinkKind.INLINE_LINK, "#field", new Span(0, 6), null, null);
    assertEquals("", l.type());
    assertEquals("field", l.member());
    assertEquals("field", l.simpleName());
    assertFalse(l.qualified());
    LinkRef t = new LinkRef(LinkKind.INLINE_LINK, "Foo", new Span(0, 3), null, null);
    assertNull(t.member());
    assertEquals("Foo", t.simpleName());
  }

  @Test
  void markdownCodeSpansWithAnyBacktickRun() {
    String src = "/// Use `a` and ``b ` c`` and ```d `` e``` done.";
    DocComment d = doc(src);
    assertEquals(3, d.codeRanges().size());
    assertEquals("`a`", slice(d, d.codeRanges().get(0)));
    assertEquals("``b ` c``", slice(d, d.codeRanges().get(1)));
    assertEquals("```d `` e```", slice(d, d.codeRanges().get(2)));
  }

  @Test
  void unmatchedBacktickIsText() {
    DocComment d = doc("/// A lone ` tick.");
    assertTrue(d.codeRanges().isEmpty());
  }

  @Test
  void fencedBlocksWithBackticksAndTildes() {
    String src = "/// Text.\n///\n/// ```java\n/// int `x`;\n/// ```\n///\n/// ~~~\n/// y\n/// ~~~\n/// After.";
    DocComment d = doc(src);
    assertEquals(2, d.codeRanges().size());
    assertTrue(slice(d, d.codeRanges().get(0)).contains("int `x`;"));
    assertTrue(slice(d, d.codeRanges().get(1)).contains("y"));
  }

  @Test
  void longerFenceNeedsLongerClose() {
    String src = "/// ````\n/// ```\n/// still code\n/// ````\n/// Text.";
    DocComment d = doc(src);
    assertEquals(1, d.codeRanges().size());
    assertTrue(slice(d, d.codeRanges().get(0)).contains("still code"));
  }

  @Test
  void unclosedFenceRunsToTheEnd() {
    DocComment d = doc("/// Text.\n/// ```\n/// code");
    assertEquals(1, d.codeRanges().size());
  }

  @Test
  void indentedCodeBlock() {
    String src = "/// Text.\n///\n///     int x = 1;\n///     int y = 2;\n///\n/// After.";
    DocComment d = doc(src);
    assertEquals(1, d.codeRanges().size());
    assertTrue(slice(d, d.codeRanges().get(0)).contains("int y = 2;"));
  }

  @Test
  void htmlPreAndCodeElements() {
    DocComment d = doc("/**\n * Text <code>foo()</code> more.\n * <pre>\n * a < b\n * </pre>\n */");
    assertEquals(2, d.codeRanges().size());
  }

  @Test
  void codeElementWithInlineTagIsNotCode() {
    DocComment d = doc("/** Text <code>{@link Foo}</code> more. */");
    assertTrue(d.codeRanges().isEmpty());
    assertEquals(1, d.links().size());
  }

  @Test
  void parseRejectsNonDocComments() {
    SourceComment c = first("// plain");
    assertThrows(IllegalArgumentException.class, () -> DocComment.parse(c));
    assertThrows(IllegalArgumentException.class, () -> DocComment.parse(c, "// plain"));
  }

  @Test
  void parseRejectsMismatchedSource() {
    SourceComment c = new SourceComment(CommentKind.JAVADOC, "/** x */", 3, 11);
    assertThrows(IllegalArgumentException.class, () -> DocComment.parse(c, "abc/** y */"));
  }

  @Test
  void offsetsStayCorrectWhenCommentIsNotAtZero() {
    String src = "package a;\n\n/**\n * Hello {@link Foo}.\n */\nclass A {}";
    DocComment d = doc(src);
    assertOffsets(d, src);
    assertEquals(src.indexOf("Foo"), d.links().get(0).span().start());
  }

  @Test
  void accessorsValidateIndexes() {
    DocComment d = doc("/** x */");
    assertEquals(d.comment().end() - 2, d.sourceStart(d.content().length()));
    assertThrows(IndexOutOfBoundsException.class, () -> d.sourceStart(99));
    assertThrows(IndexOutOfBoundsException.class, () -> d.sourceEnd(99));
    assertThrows(IllegalArgumentException.class, () -> d.slice(new Span(0, 99)));
  }

  @Test
  void listsAreUnmodifiable() {
    DocComment d = doc("/** x */");
    assertThrows(UnsupportedOperationException.class, () -> d.tags().add(null));
    assertThrows(UnsupportedOperationException.class, () -> d.links().add(null));
    assertThrows(UnsupportedOperationException.class, () -> d.inlineTags().add(null));
    assertThrows(UnsupportedOperationException.class, () -> d.codeRanges().add(null));
    assertThrows(UnsupportedOperationException.class, () -> d.prose().add(null));
  }

  private static List<String> proseTexts(DocComment d) {
    return d.prose().stream().map(p -> p.text()).toList();
  }
}
