/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import static io.github.stringdotjar.jlint.doc.TestSupport.assertProseOffsets;
import static io.github.stringdotjar.jlint.doc.TestSupport.joined;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.CommentScanner;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProseExtractorTest {

  private static List<Prose> extract(String source) {
    List<Prose> list = ProseExtractor.extract(Path.of("A.java"), source, CommentScanner.scan(source));
    for (Prose p : list) {
      assertProseOffsets(p, source);
    }
    return list;
  }

  private static String texts(String source) {
    return joined(extract(source));
  }

  @Test
  void summaryBodyAndTags() {
    String src = "/**\n * Computes the sum. It is fast.\n *\n * <p>More details here.\n *\n"
        + " * @param a the first number\n * @return the total\n */";
    assertEquals(
        "J:Computes the sum. | J:It is fast.\nMore details here. | T@param:the first number | T@return:the total",
        texts(src));
  }

  @Test
  void proseKindsAreAssigned() {
    List<Prose> list = extract("/** One. Two.\n * @throws X when bad */");
    assertEquals(ProseKind.JAVADOC_SUMMARY, list.get(0).kind());
    assertEquals(ProseKind.JAVADOC_BODY, list.get(1).kind());
    assertEquals(ProseKind.TAG_DESCRIPTION, list.get(2).kind());
    assertEquals("throws", list.get(2).tag());
  }

  @Test
  void codeAndInlineTagsAreRemoved() {
    assertEquals("J:Use to compute the value.", texts("/** Use {@code foo()} to compute the {@value #X} value. */"));
  }

  @Test
  void codeBeforePunctuationLeavesNoSpace() {
    assertEquals("J:Returns the.", texts("/** Returns the {@code x}. */"));
  }

  @Test
  void linksKeepLabelOrSimpleName() {
    assertEquals("J:See List, the size and bar and Entry.",
        texts("/** See {@link java.util.List}, {@link #size() the size} and {@link Foo#bar(int)} and "
            + "{@linkplain Map.Entry}. */"));
  }

  @Test
  void literalAndSummaryTagsKeepTheirText() {
    assertEquals("J:Shows a <b> sign. | J:Two.", texts("/** Shows a {@literal <b>} sign. Two. */"));
  }

  @Test
  void htmlTagsAndEntitiesAreCleaned() {
    String src = "/** Is <b>bold</b> &amp; <i>italic</i> &lt;ok&gt; &#65;. */";
    assertEquals("J:Is bold & italic <ok> A.", texts(src));
  }

  @Test
  void htmlParagraphsAndListsBecomeBreaks() {
    String src = "/**\n * Intro.\n * <ul>\n *   <li>First item\n *   <li>Second item\n * </ul>\n * <p>Last words.\n */";
    assertEquals("J:Intro. | J:First item\nSecond item\nLast words.", texts(src));
  }

  @Test
  void preBlocksAreRemoved() {
    String src = "/**\n * Example:\n * <pre>{@code\n * int x = 1. Hello\n * }</pre>\n * After it.\n */";
    assertEquals("J:Example: | J:After it.", texts(src));
  }

  @Test
  void htmlCommentsAreRemoved() {
    assertEquals("J:Visible text.", texts("/** Visible <!-- hidden. --> text. */"));
  }

  @Test
  void markdownProseDropsMarkup() {
    String src = "/// A **bold** and _italic_ word, plus `code` and [String] and [the list][java.util.List].\n"
        + "/// See [docs](https://example.org/a_b).";
    assertEquals("J:A bold and italic word, plus and String and the list. | J:See docs.", texts(src));
  }

  @Test
  void markdownIntraWordUnderscoresAndStarsStayText() {
    assertEquals("J:Use snake_case and 2 * 3 here.", texts("/// Use snake_case and 2 * 3 here."));
  }

  @Test
  void markdownHeadingsListsQuotesAndFences() {
    String src = "/// Summary line.\n///\n/// # Heading\n///\n/// - first item\n/// - second item\n///\n"
        + "/// > quoted text\n///\n/// ```java\n/// int x = 1.\n/// ```\n///\n/// 1. numbered\n/// Done now.";
    assertEquals("J:Summary line. | J:Heading\nfirst item\nsecond item\nquoted text\nnumbered Done now.", texts(src));
  }

  @Test
  void markdownIndentedCodeIsRemoved() {
    String src = "/// Before.\n///\n///     code here.\n///\n/// After.";
    assertEquals("J:Before. | J:After.", texts(src));
  }

  @Test
  void markdownImageKeepsAltText() {
    assertEquals("J:A logo here.", texts("/// A ![logo](a.png) here."));
  }

  @Test
  void markdownEscapesAreUnescaped() {
    assertEquals("J:A * star.", texts("/// A \\* star."));
  }

  @Test
  void markdownInlineTagsStillWork() {
    assertEquals("J:Use now. | T@return:the Foo", texts("/// Use {@code x} now.\n/// @return the {@link Foo}"));
  }

  @Test
  void tagsThatAreNotProseAreSkipped() {
    String src = "/**\n * Text.\n * @author Jane Doe\n * @since 1.0\n * @version 2\n * @see Foo\n * @deprecated gone soon\n */";
    assertEquals("J:Text. | T@deprecated:gone soon", texts(src));
  }

  @Test
  void unknownTagDescriptionsAreProse() {
    assertEquals("J:Text. | T@implNote:careful here", texts("/** Text.\n * @implNote careful here */"));
  }

  @Test
  void lineCommentsAreMerged() {
    String src = "class A {\n  // First line\n  // second line\n  int x;\n  // Another one.\n}";
    assertEquals("L:First line second line | L:Another one.", texts(src));
  }

  @Test
  void blankLineCommentSeparatesParagraphs() {
    assertEquals("L:One.\nTwo.", texts("// One.\n//\n// Two."));
  }

  @Test
  void trailingCommentsAreNotMerged() {
    String src = "int a; // trailing note\n// own line\nint b;";
    assertEquals("L:trailing note | L:own line", texts(src));
  }

  @Test
  void trailingCommentDoesNotAbsorbNextLine() {
    String src = "int a; // one\n// two\n// three";
    assertEquals("L:one | L:two three", texts(src));
  }

  @Test
  void gapBetweenLineCommentsSeparatesThem() {
    assertEquals("L:One. | L:Two.", texts("// One.\n\n// Two."));
  }

  @Test
  void crlfLineComments() {
    assertEquals("L:One two", texts("// One\r\n// two\r\nint a;"));
  }

  @Test
  void blockComments() {
    String src = "/*\n * Plain block comment.\n * Second line.\n */\nint a;";
    assertEquals("B:Plain block comment. Second line.", texts(src));
    assertEquals("B:Short note", texts("/* Short note */"));
  }

  @Test
  void suppressionAndToolDirectivesAreSkipped() {
    assertEquals("", texts("// jlint:ignore line-length\nint a;"));
    assertEquals("", texts("//jlint:ignore-next-line x\n"));
    assertEquals("", texts("/* jlint:ignore x */"));
    assertEquals("", texts("// noinspection unchecked\n"));
    assertEquals("", texts("// @formatter:off\n"));
    assertEquals("", texts("// CHECKSTYLE:OFF\n"));
    assertEquals("", texts("// NOSONAR\n"));
  }

  @Test
  void licenseHeadersAreSkipped() {
    assertEquals("", texts("/*\n * Copyright (c) 2026 someone\n *\n * Licensed under the MIT License.\n */\nclass A {}"));
    assertEquals("", texts("/* licensed to the foundation */"));
    assertEquals("", texts("// SPDX-License-Identifier: MIT\nclass A {}"));
    assertEquals("", texts("// Copyright 2026 Someone\n// All rights reserved.\nclass A {}"));
    assertEquals("L:Two", texts("// Copyright 2026 Someone\n\n// Two"));
    assertEquals("B:The copyright of this is clear.", texts("/* The copyright of this is clear. */"));
  }

  @Test
  void directiveEndsAMergedGroup() {
    assertEquals("L:One | L:Two", texts("// One\n// jlint:ignore x\n// Two"));
  }

  @Test
  void commentedOutCodeIsSkipped() {
    assertEquals("", texts("// int x = 5;\n"));
    assertEquals("", texts("// foo.bar(1, 2);\n"));
    assertEquals("", texts("// if (a > b) {\n//   run();\n// }\n"));
    assertEquals("", texts("// @Override\n// public void run() {\n// }\n"));
    assertEquals("", texts("// foo.bar(baz)\n"));
    assertEquals("", texts("// public static final int X = 5\n"));
    assertEquals("", texts("// else {\n"));
    assertEquals("", texts("/*\n * int x = 5;\n * run();\n */"));
  }

  @Test
  void proseMixedWithCodeKeepsTheSentences() {
    String src = "// Explain the next step carefully here.\n// For example this works well.\n// run();\n// And so on.";
    assertEquals("L:Explain the next step carefully here. For example this works well.\nAnd so on.", texts(src));
  }

  @Test
  void sentencesThatLookAlmostLikeCodeStayProse() {
    assertEquals("L:Return the sum of both values.", texts("// Return the sum of both values."));
    assertEquals("L:Use public APIs only", texts("// Use public APIs only"));
    assertEquals("L:Call foo() to start", texts("// Call foo() to start"));
  }

  @Test
  void looksLikeCodeHeuristic() {
    assertTrue(ProseExtractor.looksLikeCode("x = 1;"));
    assertTrue(ProseExtractor.looksLikeCode("}"));
    assertTrue(ProseExtractor.looksLikeCode("try {"));
    assertTrue(ProseExtractor.looksLikeCode("synchronized (lock) {"));
    assertTrue(ProseExtractor.looksLikeCode("final int x = 3"));
    assertTrue(ProseExtractor.looksLikeCode("@SuppressWarnings(\"x\")"));
    assertTrue(!ProseExtractor.looksLikeCode(""));
    assertTrue(!ProseExtractor.looksLikeCode("A normal sentence."));
  }

  @Test
  void separatorCommentsProduceNothing() {
    assertEquals("", texts("// ------------\n"));
    assertEquals("", texts("//////////\n"));
    assertEquals("", texts("/* ******** */"));
  }

  @Test
  void emptyInput() {
    assertEquals("", texts(""));
    assertEquals("", texts("class A {}"));
  }

  @Test
  void mixedFileKeepsSourceOrder() {
    String src = "/** Doc one. */\nclass A {\n  // inline note\n  /// Markdown doc.\n  void f() {}\n  /* block note */\n}";
    assertEquals("J:Doc one. | L:inline note | J:Markdown doc. | B:block note", texts(src));
  }

  @Test
  void textBlocksAndStringsAreNotComments() {
    String src = "String s = \"// not a comment\";\n// real one\n";
    assertEquals("L:real one", texts(src));
  }

  @Test
  void proseOffsetsPointAtRealCharacters() {
    String src = "/**\n * Hello {@link java.util.List} and <b>bold</b> text &amp; more.\n * @param x the {@code x} value\n */";
    for (Prose p : extract(src)) {
      assertProseOffsets(p, src);
    }
    Prose summary = extract(src).get(0);
    int at = summary.text().indexOf("List");
    assertEquals("List", src.substring(summary.sourceStart(at), summary.sourceEnd(at + 4)));
    int bold = summary.text().indexOf("bold");
    assertEquals("bold", src.substring(summary.sourceStart(bold), summary.sourceEnd(bold + 4)));
    int amp = summary.text().indexOf('&');
    assertEquals("&amp;", src.substring(summary.sourceStart(amp), summary.sourceEnd(amp + 1)));
  }
}
