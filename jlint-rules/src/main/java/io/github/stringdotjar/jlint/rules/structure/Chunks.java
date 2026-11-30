/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.SourceComment;
import java.util.HashMap;
import java.util.Map;

/**
 * Finds the text a member "owns": the member itself, the comments directly above it, and a comment on its last line.
 *
 * <p>Moving a member must move its Javadoc and its notes with it. A comment belongs to the member below it when it
 * starts its own line and nothing but a line break separates it from the member (a blank line cuts the link). A
 * comment belongs to the member above it when it follows the member on the same line and nothing else follows it.
 */
final class Chunks {

  private final String source;
  private final Map<Integer, SourceComment> byEnd = new HashMap<>();
  private final Map<Integer, SourceComment> byStart = new HashMap<>();

  Chunks(RuleContext ctx) {
    this.source = ctx.source();
    for (SourceComment comment : ctx.comments()) {
      byEnd.put(comment.end(), comment);
      byStart.put(comment.start(), comment);
    }
  }

  /**
   * Returns the offset where a member and its leading comments begin.
   *
   * @param memberStart the start offset of the member itself
   * @return the start of the first comment directly above it, or {@code memberStart}
   */
  int start(int memberStart) {
    int cur = memberStart;
    if (!startsLine(cur)) {
      return cur;
    }
    while (true) {
      int end = lineBreakBefore(cur);
      SourceComment comment = end < 0 ? null : byEnd.get(end);
      if (comment == null && end >= 0) {
        comment = byEnd.get(skipBlanksBack(end));
      }
      if (comment == null || !startsLine(comment.start())) {
        return cur;
      }
      cur = comment.start();
    }
  }

  /**
   * Returns the offset where a member and its trailing same-line comment end.
   *
   * @param memberEnd the end offset of the member itself
   * @return the end of a comment that follows on the same line, or {@code memberEnd}
   */
  int end(int memberEnd) {
    int p = memberEnd;
    while (p < source.length() && (source.charAt(p) == ' ' || source.charAt(p) == '\t')) {
      p++;
    }
    SourceComment comment = byStart.get(p);
    if (comment == null) {
      return memberEnd;
    }
    int q = comment.end();
    while (q < source.length() && (source.charAt(q) == ' ' || source.charAt(q) == '\t' || source.charAt(q) == '\r')) {
      q++;
    }
    boolean lineEnds = q >= source.length() || source.charAt(q) == '\n';
    return lineEnds ? comment.end() : memberEnd;
  }

  /**
   * Tells whether only blanks come before an offset on its line.
   *
   * @param offset a source offset
   * @return true when the offset is at, or only after indentation at, the start of a line
   */
  boolean startsLine(int offset) {
    int p = offset;
    while (p > 0 && (source.charAt(p - 1) == ' ' || source.charAt(p - 1) == '\t')) {
      p--;
    }
    return p == 0 || source.charAt(p - 1) == '\n';
  }

  private int lineBreakBefore(int offset) {
    int p = offset;
    while (p > 0 && (source.charAt(p - 1) == ' ' || source.charAt(p - 1) == '\t')) {
      p--;
    }
    if (p == 0 || source.charAt(p - 1) != '\n') {
      return -1;
    }
    p--;
    if (p > 0 && source.charAt(p - 1) == '\r') {
      p--;
    }
    return p;
  }

  private int skipBlanksBack(int offset) {
    int p = offset;
    while (p > 0 && (source.charAt(p - 1) == ' ' || source.charAt(p - 1) == '\t')) {
      p--;
    }
    return p;
  }
}
