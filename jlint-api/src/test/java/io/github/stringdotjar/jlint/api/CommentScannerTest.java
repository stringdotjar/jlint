/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class CommentScannerTest {

  private static List<CommentKind> kinds(String source) {
    return CommentScanner.scan(source).stream().map(SourceComment::kind).toList();
  }

  @Test
  void findsEveryKind() {
    String source = """
        /** Doc. */
        class A {
          // line
          /* block */
          /// markdown
          void m() {}
        }
        """;
    List<SourceComment> comments = CommentScanner.scan(source);
    assertEquals(List.of(CommentKind.JAVADOC, CommentKind.LINE, CommentKind.BLOCK, CommentKind.MARKDOWN_DOC),
        comments.stream().map(SourceComment::kind).toList());
    for (SourceComment comment : comments) {
      assertEquals(comment.text(), source.substring(comment.start(), comment.end()));
    }
    assertEquals("// line", comments.get(1).text());
  }

  @Test
  void groupsConsecutiveMarkdownLines() {
    String source = "  /// First.\n  /// Second.\r\n\t/// Third.\n\n/// Other.\n";
    List<SourceComment> comments = CommentScanner.scan(source);
    assertEquals(2, comments.size());
    assertEquals("/// First.\n  /// Second.\r\n\t/// Third.", comments.get(0).text());
    assertEquals("/// Other.", comments.get(1).text());
  }

  @Test
  void markdownStopsAtOtherLines() {
    List<SourceComment> comments = CommentScanner.scan("/// Doc.\n// plain\n/// Again.");
    assertEquals(List.of(CommentKind.MARKDOWN_DOC, CommentKind.LINE, CommentKind.MARKDOWN_DOC),
        comments.stream().map(SourceComment::kind).toList());
  }

  @Test
  void tripleSlashAfterCodeOrWithFourSlashesIsLineComment() {
    assertEquals(List.of(CommentKind.LINE), kinds("int x; /// trailing"));
    assertEquals(List.of(CommentKind.LINE), kinds("//// banner"));
    assertEquals(List.of(CommentKind.MARKDOWN_DOC), kinds("///"));
  }

  @Test
  void emptyBlockCommentIsNotJavadoc() {
    assertEquals(List.of(CommentKind.BLOCK), kinds("/**/ int x;"));
    assertEquals(List.of(CommentKind.JAVADOC), kinds("/***/"));
  }

  @Test
  void unterminatedBlockRunsToEnd() {
    List<SourceComment> comments = CommentScanner.scan("int x; /* open");
    assertEquals(1, comments.size());
    assertEquals("/* open", comments.getFirst().text());
  }

  @Test
  void ignoresMarkersInsideLiterals() {
    String source = """
        String a = "// not a comment \\" /* still not */";
        char b = '/';
        char c = '\\'';
        String d = \"""
            /* not a comment */ \\\""" // nope
            \""";
        // real
        """;
    List<SourceComment> comments = CommentScanner.scan(source);
    assertEquals(1, comments.size());
    assertEquals("// real", comments.getFirst().text());
  }

  @Test
  void unterminatedLiteralsStopAtLineEndOrText() {
    assertEquals(List.of(CommentKind.LINE), kinds("String s = \"open\n// real"));
    assertEquals(List.of(), kinds("String s = \"open"));
    assertEquals(List.of(), kinds("String s = \"\"\"\nnever closed"));
    assertEquals(List.of(), kinds("String s = \"\\"));
  }

  @Test
  void resultIsUnmodifiable() {
    List<SourceComment> comments = CommentScanner.scan("// a");
    assertThrows(UnsupportedOperationException.class, comments::clear);
  }

  @Test
  void sourceCommentValidatesOffsets() {
    assertThrows(IllegalArgumentException.class, () -> new SourceComment(CommentKind.LINE, "// a", 0, 3));
    assertThrows(IllegalArgumentException.class, () -> new SourceComment(CommentKind.LINE, "", -1, -1));
    assertTrue(new SourceComment(CommentKind.LINE, "// a", 2, 6).end() == 6);
  }
}
