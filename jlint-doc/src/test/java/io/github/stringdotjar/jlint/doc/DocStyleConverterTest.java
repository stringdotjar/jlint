/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import static io.github.stringdotjar.jlint.doc.TestSupport.first;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.CommentScanner;
import io.github.stringdotjar.jlint.api.DocStyle;
import io.github.stringdotjar.jlint.api.SourceComment;
import io.github.stringdotjar.jlint.api.TextEdit;
import org.junit.jupiter.api.Test;

class DocStyleConverterTest {

  private static String md(String source) {
    DocStyleConverter.Result r = DocStyleConverter.toMarkdown(first(source), source);
    assertTrue(r.ok(), "refused: " + r.reason() + " for " + source);
    return r.text();
  }

  private static String classic(String source) {
    DocStyleConverter.Result r = DocStyleConverter.toClassic(first(source), source);
    assertTrue(r.ok(), "refused: " + r.reason() + " for " + source);
    return r.text();
  }

  private static String refusedMd(String source) {
    DocStyleConverter.Result r = DocStyleConverter.toMarkdown(first(source), source);
    assertFalse(r.ok(), "should be refused: " + source);
    assertNull(r.text());
    return r.reason();
  }

  private static String refusedClassic(String source) {
    DocStyleConverter.Result r = DocStyleConverter.toClassic(first(source), source);
    assertFalse(r.ok(), "should be refused: " + source);
    return r.reason();
  }

  private static void roundTrip(String classicSource) {
    String markdown = md(classicSource);
    assertEquals(classicSource, classic(markdown), "markdown form was:\n" + markdown);
  }

  private static void roundTripMarkdown(String markdownSource) {
    String c = classic(markdownSource);
    assertEquals(markdownSource, md(c), "classic form was:\n" + c);
  }

  @Test
  void singleLineToMarkdown() {
    assertEquals("/// Returns the `x` value.", md("/** Returns the {@code x} value. */"));
  }

  @Test
  void multiLineToMarkdownKeepsIndentation() {
    String src = "class A {\n  /**\n   * Summary line.\n   *\n   * <p>Second paragraph with {@link Foo} and "
        + "{@link Foo#bar label}.\n   *\n   * @param x the x\n   * @return y\n   */\n  void f() {}\n}";
    assertEquals("/// Summary line.\n  ///\n  /// Second paragraph with [Foo] and [`label`][Foo#bar].\n  ///\n"
        + "  /// @param x the x\n  /// @return y", md(src));
  }

  @Test
  void multiLineToClassicKeepsIndentation() {
    String src = "class A {\n  /// Summary line.\n  ///\n  /// Second paragraph with [Foo] and [`label`][Foo#bar].\n"
        + "  ///\n  /// @param x the x\n  /// @return y\n  void f() {}\n}";
    assertEquals("/**\n   * Summary line.\n   *\n   * <p>Second paragraph with {@link Foo} and "
        + "{@link Foo#bar label}.\n   *\n   * @param x the x\n   * @return y\n   */", classic(src));
  }

  @Test
  void roundTripSingleLine() {
    roundTrip("/** Returns the {@code x} value. */");
    roundTrip("/** Links to {@link Foo} and {@link Foo#bar(int) the bar}. */");
  }

  @Test
  void roundTripParagraphsAndTags() {
    roundTrip("/**\n * Summary.\n *\n * <p>Second paragraph.\n *\n * <p>Third paragraph.\n *\n * @param a first\n"
        + " * @param b second\n * @return result\n * @throws java.io.IOException if broken\n */");
  }

  @Test
  void roundTripIndentedComment() {
    String original = "/**\n   * Summary.\n   *\n   * <p>More.\n   */";
    String file = "class A {\n  " + original + "\n}";
    String markdown = md(file);
    assertEquals("/// Summary.\n  ///\n  /// More.", markdown);
    assertEquals(original, classic("class A {\n  " + markdown + "\n}"));
  }

  @Test
  void roundTripListsAndEmphasis() {
    roundTrip("/**\n * Summary.\n *\n * <ul>\n *   <li>first with <em>emphasis</em>\n *   <li>second with <strong>bold</strong>\n"
        + " * </ul>\n */");
    roundTrip("/**\n * Summary.\n *\n * <ol>\n *   <li>one\n *   <li>two\n * </ol>\n */");
  }

  @Test
  void roundTripPreBlocks() {
    roundTrip("/**\n * Example.\n *\n * <pre>{@code\n * int x = 1;\n * if (x > 0) {\n *   run();\n * }\n * }</pre>\n *\n"
        + " * <p>After the block.\n */");
  }

  @Test
  void roundTripMarkdownToClassicAndBack() {
    roundTripMarkdown("/// Summary with `code` and [Foo].\n///\n/// Second paragraph with _soft_ and **hard** text.\n///\n"
        + "/// @return a value");
    roundTripMarkdown("/// Summary.\n///\n/// - one\n/// - two\n///\n/// Closing words.");
  }

  @Test
  void boldItalicAndAnchorConversions() {
    assertEquals("/// A _b_ and **c** and [d](http://x.y/z) here.",
        md("/** A <i>b</i> and <b>c</b> and <a href=\"http://x.y/z\">d</a> here. */"));
    assertEquals("/** A <em>b</em> and <strong>c</strong> and <a href=\"http://x.y/z\">d</a> here. */",
        classic("/// A _b_ and **c** and [d](http://x.y/z) here."));
  }

  @Test
  void codeElementBecomesCodeSpan() {
    assertEquals("/// Use `a < b` here.", md("/** Use <code>a &lt; b</code> here. */"));
  }

  @Test
  void codeSpansWithBackticksAndPadding() {
    assertEquals("/// See ``a ` b`` here.", md("/** See {@code a ` b} here. */"));
    assertEquals("/// See `` `x `` here.", md("/** See {@code `x} here. */"));
    assertEquals("/** See {@code a ` b} here. */", classic("/// See ``a ` b`` here."));
    assertEquals("/** See {@code x} here. */", classic("/// See ` x ` here."));
  }

  @Test
  void multilineCodeIsCollapsed() {
    assertEquals("/// See `a b` here.", md("/** See {@code a\n * b} here. */"));
  }

  @Test
  void otherInlineTagsAreKeptVerbatim() {
    assertEquals("/// Value {@value #LIMIT} and {@inheritDoc}.", md("/** Value {@value #LIMIT} and {@inheritDoc}. */"));
    assertEquals("/** Value {@value #LIMIT} and {@inheritDoc}. */", classic("/// Value {@value #LIMIT} and {@inheritDoc}."));
  }

  @Test
  void literalTag() {
    assertEquals("/// Shows plain text.", md("/** Shows {@literal plain text}. */"));
    refusedMd("/** Shows {@literal a < b}. */");
    refusedMd("/** Shows {@literal a*b}. */");
  }

  @Test
  void collapsedAndReferenceLinks() {
    refusedClassic("/// See [Foo][].");
    assertEquals("/** See {@linkplain Foo the foo}. */", classic("/// See [the foo][Foo]."));
    assertEquals("/** See {@link Foo the foo}. */", classic("/// See [`the foo`][Foo]."));
    assertEquals("/** See {@link Foo a&lt;b}. */", classic("/// See [`a<b`][Foo]."));
    assertEquals("/** See {@link #bar()}. */", classic("/// See [#bar()]."));
    assertEquals("/// See [#bar()].", md("/** See {@link #bar()}. */"));
  }

  @Test
  void entitiesAndAnglesInMarkdown() {
    assertEquals("/** A <b> and a &amp; b and x &gt; y and &lt;3. */", classic("/// A <b> and a & b and x > y and <3."));
    assertEquals("/** Keep &amp; and &lt; and &#65; here. */", classic("/// Keep &amp; and &lt; and &#65; here."));
    assertEquals("/** Go to <a href=\"http://a.b\">http://a.b</a> now. */", classic("/// Go to <http://a.b> now."));
    assertEquals("/** Escaped * star and _ score. */", classic("/// Escaped \\* star and \\_ score."));
    assertEquals("/** Brace { is fine and [x] too. */", classic("/// Brace { is fine and [x] too."));
  }

  @Test
  void rawHtmlPassesThroughToClassic() {
    assertEquals("/** Some <kbd>Ctrl</kbd> key. */", classic("/// Some <kbd>Ctrl</kbd> key."));
  }

  @Test
  void fencedBlocksToPre() {
    String src = "/// Example.\n///\n/// ```java\n/// int x = 1;\n/// if (x > 0) {\n///   run();\n/// }\n/// ```\n///\n/// After.";
    assertEquals("/**\n * Example.\n *\n * <pre>{@code\n * int x = 1;\n * if (x > 0) {\n *   run();\n * }\n * }</pre>\n *\n"
        + " * <p>After.\n */", classic(src));
    assertEquals("/**\n * <pre>{@code\n * a\n * }</pre>\n */", classic("/// ~~~\n/// a\n/// ~~~"));
  }

  @Test
  void preWithLongBackticksGetsLongFence() {
    String src = "/**\n * <pre>{@code\n * ```\n * x\n * }</pre>\n */";
    assertEquals("/// ````\n/// ```\n/// x\n/// ````", md(src));
  }

  @Test
  void preOnSameLine() {
    assertEquals("/// ```\n/// int x\n/// ```", md("/**\n * <pre>{@code int x}</pre>\n */"));
  }

  @Test
  void blockTagContinuationLines() {
    String src = "/**\n * Text.\n * @param x the x\n *     continues here\n * @return y\n */";
    assertEquals("/// Text.\n/// @param x the x\n/// continues here\n/// @return y", md(src));
    assertEquals("/**\n * Text.\n * @param x the x\n * continues here\n * @return y\n */",
        classic("/// Text.\n/// @param x the x\n/// continues here\n/// @return y"));
  }

  @Test
  void tagOnlyComments() {
    assertEquals("/// @return the thing", md("/** @return the thing */"));
    assertEquals("/** @return the thing */", classic("/// @return the thing"));
    assertEquals("/// @param <T> the type", md("/** @param <T> the type */"));
  }

  @Test
  void emptyComments() {
    assertEquals("///", md("/** */"));
    assertEquals("/** */", classic("///"));
  }

  @Test
  void crlfIsPreserved() {
    String src = "/**\r\n * One.\r\n *\r\n * <p>Two.\r\n */";
    assertEquals("/// One.\r\n///\r\n/// Two.", md(src));
    assertEquals("/**\r\n * One.\r\n *\r\n * <p>Two.\r\n */", classic("/// One.\r\n///\r\n/// Two."));
  }

  @Test
  void alreadyConvertedCommentsAreReturnedUnchanged() {
    assertEquals("/// Fine.", md("/// Fine."));
    assertEquals("/** Fine. */", classic("/** Fine. */"));
  }

  @Test
  void convertByStyle() {
    String src = "/** One. */";
    SourceComment c = first(src);
    assertEquals("/// One.", DocStyleConverter.convert(c, src, DocStyle.MARKDOWN).text());
    String m = "/// One.";
    assertEquals("/** One. */", DocStyleConverter.convert(first(m), m, DocStyle.CLASSIC).text());
    assertThrows(IllegalArgumentException.class, () -> DocStyleConverter.convert(c, src, DocStyle.EITHER));
  }

  @Test
  void editCoversTheCommentRange() {
    String src = "int a;\n/** One. */\nint b;";
    SourceComment c = first(src);
    DocStyleConverter.Result r = DocStyleConverter.toMarkdown(c, src);
    TextEdit edit = r.edit(c);
    assertEquals(c.start(), edit.start());
    assertEquals(c.end(), edit.end());
    assertEquals("/// One.", edit.replacement());
    DocStyleConverter.Result refused = new DocStyleConverter.Result(null, "no");
    assertThrows(IllegalStateException.class, () -> refused.edit(c));
  }

  @Test
  void nonDocCommentsAreRejected() {
    String src = "// plain";
    assertThrows(IllegalArgumentException.class, () -> DocStyleConverter.toMarkdown(first(src), src).ok());
    assertThrows(IllegalArgumentException.class, () -> DocStyleConverter.toClassic(first(src), src).ok());
  }

  @Test
  void commentNotAtLineStartIsRefused() {
    assertTrue(refusedMd("int a; /** One. */").contains("own line"));
  }

  @Test
  void refusesUnsupportedHtml() {
    assertTrue(refusedMd("/** A <h2>head</h2> here. */").contains("h2"));
    assertTrue(refusedMd("/** A<br>break. */").contains("br"));
    assertTrue(refusedMd("/** A </b> stray. */").contains("closing"));
    assertTrue(refusedMd("/** A <b>open never closed. */").contains("not closed"));
    refusedMd("/** A <b><b>x</b></b> nested. */");
    refusedMd("/** A <b> </b> empty. */");
    refusedMd("/** A <b>x </b> edge. */");
    refusedMd("/** A<b>x</b>glued. */");
    refusedMd("/** A <a name=\"x\">y</a>. */");
    refusedMd("/** A <a href=\"x\">[y]</a>. */");
    refusedMd("/** A <code><b>x</b></code>. */");
    refusedMd("/** A <table><tr><td>x</td></tr></table>. */");
  }

  @Test
  void refusesLinkplainWithoutLabel() {
    assertTrue(refusedMd("/** See {@linkplain Foo}. */").contains("linkplain"));
  }

  @Test
  void linkplainBecomesPlainLabel() {
    assertEquals("/// See [the foo][Foo].", md("/** See {@linkplain Foo the foo}. */"));
    assertEquals("/** See {@linkplain Foo the foo}. */", classic("/// See [the foo][Foo]."));
  }

  @Test
  void linkLabelBecomesCodeSpan() {
    assertEquals("/// See [`the foo`][Foo].", md("/** See {@link Foo the foo}. */"));
    refusedMd("/** See {@link Foo the {@code x}}. */");
    refusedMd("/** See {@link Foo a &lt; b}. */");
  }

  @Test
  void linkplainLabelsMayHoldCode() {
    assertEquals("/// See [the `x`][Foo].", md("/** See {@linkplain Foo the {@code x}}. */"));
  }

  @Test
  void refusesLinksThatCannotBeReferences() {
    refusedMd("/** See {@link foo}. */");
    refusedMd("/** See {@link 1 bar}. */");
    refusedMd("/** See {@link Foo the [x] foo}. */");
  }

  @Test
  void refusesMarkdownSpecialCharactersInPlainText() {
    refusedMd("/** A * star. */");
    refusedMd("/** A back`tick. */");
    refusedMd("/** An [array]. */");
    refusedMd("/** A back\\slash. */");
    refusedMd("/** A _under score. */");
    refusedMd("/** A ~~strike~~ out. */");
    assertEquals("/// Fine snake_case here and a~b.", md("/** Fine snake_case here and a~b. */"));
  }

  @Test
  void refusesLinesThatWouldBecomeBlocks() {
    refusedMd("/**\n * Text\n * # not heading\n */");
    refusedMd("/**\n * Text\n * - not list\n */");
    refusedMd("/**\n * Text\n * 1. not list\n */");
    refusedMd("/**\n * Text\n * > not quote\n */");
    refusedMd("/**\n * Text\n * ---\n */");
    refusedMd("/**\n * Text\n * ```\n */");
  }

  @Test
  void refusesBadLists() {
    refusedMd("/**\n * <ul>\n *   <li>a\n *   <li>b\n */");
    refusedMd("/**\n * <ul>\n *   <li>a\n *   <ul>\n *     <li>b\n *   </ul>\n * </ul>\n */");
    refusedMd("/**\n * <li>a\n */");
    refusedMd("/**\n * </ul>\n */");
    refusedMd("/**\n * <ul>\n *   <li><p>a\n * </ul>\n */");
    refusedMd("/**\n * <ul>\n *   text\n *   <li>a\n * </ul>\n */");
    refusedMd("/**\n * <ul>\n *   <li>\n * </ul>\n */");
  }

  @Test
  void refusesBadPreBlocks() {
    refusedMd("/**\n * <pre>\n * plain\n * </pre>\n */");
    refusedMd("/**\n * <pre>{@code x} trailing</pre>\n */");
  }

  @Test
  void refusesBadTagHeaders() {
    refusedMd("/**\n * @see {@link Foo}\n */");
  }

  @Test
  void refusesUnclosedInlineTag() {
    refusedMd("/** A {@code x here. */");
  }

  @Test
  void refusesMarkdownConstructsWithoutClassicForm() {
    refusedClassic("/// # Heading");
    refusedClassic("/// > quote");
    refusedClassic("/// ---");
    refusedClassic("/// [x]: http://a.b");
    refusedClassic("/// Text\n///\n///     indented code");
    refusedClassic("/// An ![image](a.png).");
    refusedClassic("/// A ~~strike~~ out.");
    refusedClassic("/// A ***both*** out.");
    refusedClassic("/// A hard  \n/// break.");
    refusedClassic("/// A hard\\\n/// break.");
    refusedClassic("/// A [text](url with space).");
    refusedClassic("/// A [text]().");
    refusedClassic("/// A [text][not a ref!].");
    refusedClassic("/// A [`x{`][Foo].");
    refusedClassic("/// A `` ``.");
    refusedClassic("/// A `a { b`.");
    refusedClassic("/// A `a } b`.");
    refusedClassic("/// A `a */ b`.");
    refusedClassic("/// A {@code x here.");
    refusedClassic("/// [Foo]: def");
    refusedClassic("/// ```\n/// a { b\n/// ```");
    refusedClassic("/// ```\n/// a */ b\n/// ```");
    refusedClassic("/// ```\n/// }\n/// ```");
    refusedClassic("/// ```\n/// not closed\n/// text");
  }

  @Test
  void refusesBadMarkdownLists() {
    refusedClassic("/// - a\n///   - nested");
    refusedClassic("/// - a\n///\n///   second paragraph");
    refusedClassic("/// @param x list\n/// - a");
  }

  @Test
  void markdownListsToClassic() {
    assertEquals("/**\n * <ul>\n *   <li>one\n *   continued\n *   <li>two\n * </ul>\n */",
        classic("/// - one\n///   continued\n/// - two"));
    assertEquals("/**\n * <ol>\n *   <li>one\n *   <li>two\n * </ol>\n *\n * <p>After.\n */",
        classic("/// 1. one\n/// 2) two\n///\n/// After."));
    assertEquals("/**\n * <ul>\n *   <li>a\n *   <li>b\n * </ul>\n */", classic("/// - a\n///\n/// - b"));
    assertEquals("/**\n * Intro.\n *\n * <ul>\n *   <li>x\n * </ul>\n */", classic("/// Intro.\n/// - x"));
  }

  @Test
  void markdownEmphasisUnmatchedStaysLiteral() {
    assertEquals("/** A * b and 2 * 3. */", classic("/// A * b and 2 * 3."));
    assertEquals("/** A snake_case. */", classic("/// A snake_case."));
  }

  @Test
  void markdownTextThenFenceThenText() {
    assertEquals("/**\n * Before.\n *\n * <pre>{@code\n * x\n * }</pre>\n */",
        classic("/// Before.\n/// ```\n/// x\n/// ```"));
  }
}
