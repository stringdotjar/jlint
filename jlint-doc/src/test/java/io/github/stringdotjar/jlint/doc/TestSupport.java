/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.CommentScanner;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.SourceComment;
import java.util.List;

final class TestSupport {

  private TestSupport() {}

  static SourceComment first(String source) {
    List<SourceComment> all = CommentScanner.scan(source);
    assertTrue(!all.isEmpty(), "no comment in: " + source);
    return all.get(0);
  }

  static DocComment doc(String source) {
    return DocComment.parse(first(source), source);
  }

  static void assertOffsets(DocComment doc, String source) {
    String content = doc.content();
    for (int i = 0; i < content.length(); i++) {
      String piece = source.substring(doc.sourceStart(i), doc.sourceEnd(i));
      if (content.charAt(i) == '\n') {
        assertTrue(piece.equals("\n") || piece.equals("\r"), "newline at " + i);
      } else {
        assertEquals(String.valueOf(content.charAt(i)), piece, "char " + i + " of " + content);
      }
    }
  }

  static void assertProseOffsets(Prose prose, String source) {
    String text = prose.text();
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      int s = prose.sourceStart(i);
      int e = prose.sourceEnd(i + 1);
      assertTrue(s <= e && e <= source.length(), "range of " + i);
      if (c != ' ' && c != '\n' && !source.startsWith("&", s)) {
        assertEquals(String.valueOf(c), source.substring(s, e), "char " + i + " of '" + text + "'");
      }
    }
  }

  static String joined(List<Prose> list) {
    StringBuilder sb = new StringBuilder();
    for (Prose p : list) {
      if (!sb.isEmpty()) {
        sb.append(" | ");
      }
      sb.append(p.kind().name().charAt(0)).append(p.tag() == null ? "" : "@" + p.tag()).append(':').append(p.text());
    }
    return sb.toString();
  }
}
