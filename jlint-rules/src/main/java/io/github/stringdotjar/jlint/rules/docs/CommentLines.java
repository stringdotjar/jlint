/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import io.github.stringdotjar.jlint.api.CommentKind;
import io.github.stringdotjar.jlint.api.SourceComment;
import java.util.ArrayList;
import java.util.List;

/** Splits a plain comment into its text lines with the comment decoration removed and offsets kept. */
final class CommentLines {

  private CommentLines() {}

  static List<Line> of(SourceComment comment, int minRun) {
    List<Line> out = new ArrayList<>();
    String raw = comment.text();
    if (comment.kind() == CommentKind.LINE) {
      out.add(new Line(raw.substring(2), comment.start() + 2));
      return out;
    }
    int from = 2;
    int to = raw.endsWith("*/") && raw.length() >= 4 ? raw.length() - 2 : raw.length();
    int i = from;
    while (i <= to) {
      int eol = i;
      while (eol < to && raw.charAt(eol) != '\n' && raw.charAt(eol) != '\r') {
        eol++;
      }
      String text = raw.substring(i, eol);
      int offset = i;
      if (i > from) {
        int lead = 0;
        while (lead < text.length() && (text.charAt(lead) == ' ' || text.charAt(lead) == '\t')) {
          lead++;
        }
        if (lead < text.length() && text.charAt(lead) == '*' && starRun(text, lead) < minRun) {
          lead++;
        }
        text = text.substring(lead);
        offset += lead;
      }
      out.add(new Line(text, comment.start() + offset));
      if (eol >= to) {
        break;
      }
      i = eol + 1;
      if (raw.charAt(eol) == '\r' && i < to && raw.charAt(i) == '\n') {
        i++;
      }
    }
    return out;
  }

  private static int starRun(String text, int from) {
    int n = 0;
    while (from + n < text.length() && text.charAt(from + n) == '*') {
      n++;
    }
    return n;
  }

  /**
   * One line of comment text.
   *
   * @param text the text of the line without delimiters or the decorative star of a block comment line
   * @param start the source offset of the first character of {@code text}
   */
  record Line(String text, int start) {}
}
