/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Finds every comment in a Java source text.
 *
 * <p>The javac tree API only exposes documentation comments that are attached to declarations, so rules that care
 * about ordinary comments, or about doc comments in odd places, need a separate lexical pass. This scanner is that
 * pass. It understands string literals, character literals and text blocks, so comment markers inside them are not
 * mistaken for comments. It does not translate Unicode escapes (a backslash, the letter u and four hex digits),
 * which practically never appear around comments.
 *
 * <p>The rules for each {@link CommentKind} are:
 *
 * <ul>
 *   <li>{@code /**} followed by anything other than {@code /} starts a {@link CommentKind#JAVADOC} comment; the
 *       empty comment {@code /**}{@code /} is a {@link CommentKind#BLOCK} comment.
 *   <li>Any other {@code /*} starts a {@link CommentKind#BLOCK} comment. An unterminated block comment runs to the end
 *       of the text.
 *   <li>A line whose first non-blank characters are exactly {@code ///} (not four or more slashes) starts a
 *       {@link CommentKind#MARKDOWN_DOC} comment, and every directly following line of the same shape belongs to the
 *       same comment. A blank line or any other line ends it.
 *   <li>Every other {@code //} starts a {@link CommentKind#LINE} comment, including {@code ///} after code on the
 *       same line. Each line comment is reported separately.
 * </ul>
 *
 * <p>Comments are returned in source order, and the end offset of a line comment excludes the line break.
 */
public final class CommentScanner {

  private CommentScanner() {}

  /**
   * Scans a source text for comments.
   *
   * @param source the complete source text of a Java file
   * @return the comments in source order, as an unmodifiable list
   */
  public static List<SourceComment> scan(CharSequence source) {
    List<SourceComment> comments = new ArrayList<>();
    int length = source.length();
    int i = 0;
    while (i < length) {
      char c = source.charAt(i);
      char next = i + 1 < length ? source.charAt(i + 1) : '\0';
      if (c == '/' && next == '/') {
        i = scanLineComment(source, i, comments);
      } else if (c == '/' && next == '*') {
        i = scanBlockComment(source, i, comments);
      } else if (c == '"') {
        i = startsWith(source, i, "\"\"\"") ? skipTextBlock(source, i + 3) : skipQuoted(source, i + 1, '"');
      } else if (c == '\'') {
        i = skipQuoted(source, i + 1, '\'');
      } else {
        i++;
      }
    }
    return Collections.unmodifiableList(comments);
  }

  private static int scanLineComment(CharSequence source, int start, List<SourceComment> out) {
    if (isMarkdownLine(source, start) && onlyBlanksBefore(source, start)) {
      int end = lineEnd(source, start);
      while (true) {
        int nextLine = skipLineBreak(source, end);
        if (nextLine == end) {
          break;
        }
        int first = skipBlanks(source, nextLine);
        if (!isMarkdownLine(source, first)) {
          break;
        }
        end = lineEnd(source, first);
      }
      out.add(comment(source, CommentKind.MARKDOWN_DOC, start, end));
      return end;
    }
    int end = lineEnd(source, start);
    out.add(comment(source, CommentKind.LINE, start, end));
    return end;
  }

  private static int scanBlockComment(CharSequence source, int start, List<SourceComment> out) {
    int length = source.length();
    int i = start + 2;
    int end = length;
    while (i + 1 < length) {
      if (source.charAt(i) == '*' && source.charAt(i + 1) == '/') {
        end = i + 2;
        break;
      }
      i++;
    }
    boolean javadoc = startsWith(source, start, "/**") && !startsWith(source, start, "/**/");
    out.add(comment(source, javadoc ? CommentKind.JAVADOC : CommentKind.BLOCK, start, end));
    return end;
  }

  private static SourceComment comment(CharSequence source, CommentKind kind, int start, int end) {
    return new SourceComment(kind, source.subSequence(start, end).toString(), start, end);
  }

  private static boolean isMarkdownLine(CharSequence source, int offset) {
    return startsWith(source, offset, "///") && !startsWith(source, offset, "////");
  }

  private static boolean onlyBlanksBefore(CharSequence source, int offset) {
    for (int i = offset - 1; i >= 0; i--) {
      char c = source.charAt(i);
      if (c == '\n' || c == '\r') {
        return true;
      }
      if (c != ' ' && c != '\t' && c != '\f') {
        return false;
      }
    }
    return true;
  }

  private static int lineEnd(CharSequence source, int offset) {
    int i = offset;
    while (i < source.length() && source.charAt(i) != '\n' && source.charAt(i) != '\r') {
      i++;
    }
    return i;
  }

  private static int skipLineBreak(CharSequence source, int offset) {
    if (offset >= source.length()) {
      return offset;
    }
    if (source.charAt(offset) == '\r') {
      return offset + 1 < source.length() && source.charAt(offset + 1) == '\n' ? offset + 2 : offset + 1;
    }
    return source.charAt(offset) == '\n' ? offset + 1 : offset;
  }

  private static int skipBlanks(CharSequence source, int offset) {
    int i = offset;
    while (i < source.length() && (source.charAt(i) == ' ' || source.charAt(i) == '\t' || source.charAt(i) == '\f')) {
      i++;
    }
    return i;
  }

  private static int skipQuoted(CharSequence source, int offset, char quote) {
    int i = offset;
    while (i < source.length()) {
      char c = source.charAt(i);
      if (c == '\\') {
        i += 2;
      } else if (c == quote) {
        return i + 1;
      } else if (c == '\n' || c == '\r') {
        return i;
      } else {
        i++;
      }
    }
    return source.length();
  }

  private static int skipTextBlock(CharSequence source, int offset) {
    int i = offset;
    while (i < source.length()) {
      char c = source.charAt(i);
      if (c == '\\') {
        i += 2;
      } else if (startsWith(source, i, "\"\"\"")) {
        return i + 3;
      } else {
        i++;
      }
    }
    return source.length();
  }

  private static boolean startsWith(CharSequence source, int offset, String prefix) {
    if (offset + prefix.length() > source.length()) {
      return false;
    }
    for (int i = 0; i < prefix.length(); i++) {
      if (source.charAt(offset + i) != prefix.charAt(i)) {
        return false;
      }
    }
    return true;
  }
}
