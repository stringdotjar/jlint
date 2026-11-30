/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.docs;

/**
 * Turns plain text into Markdown that renders exactly as written.
 *
 * <p>Rule metadata is plain text, not Markdown, so a description that mentions {@code a_b_c} or a table cell that
 * contains a pipe must not be read as emphasis or as a column break. Every piece of text from metadata goes through
 * one of these methods before it lands in a generated page.
 */
final class Markdown {

  private static final String SPECIAL = "\\`*_[]<>|";

  private Markdown() {}

  /**
   * Escapes prose so that it renders literally, keeping its line breaks.
   *
   * <p>Characters with an inline meaning get a backslash, and a line that would start a heading, a quote, a list or
   * a thematic break gets that marker escaped.
   *
   * @param text the plain text
   * @return the escaped Markdown
   */
  static String text(String text) {
    StringBuilder out = new StringBuilder(text.length() + 16);
    boolean lineStart = true;
    int escapeAt = -1;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (lineStart && c != ' ') {
        escapeAt = blockMarker(text, i);
      }
      if (i == escapeAt || SPECIAL.indexOf(c) >= 0) {
        out.append('\\');
      }
      out.append(c);
      if (c == '\n') {
        lineStart = true;
      } else if (c != ' ') {
        lineStart = false;
      }
    }
    return out.toString();
  }

  /**
   * Escapes text for one table cell, which must stay on one line.
   *
   * @param text the plain text
   * @return the escaped Markdown, with line breaks turned into spaces
   */
  static String cell(String text) {
    return text(oneLine(text));
  }

  /**
   * Formats text as an inline code span that is safe in a table cell.
   *
   * <p>The span uses more backticks than the longest run of backticks inside the text, and pipes are escaped
   * because tables split cells on them even inside code spans.
   *
   * @param text the code
   * @return the code span
   */
  static String code(String text) {
    String body = oneLine(text);
    String fence = "`".repeat(longestRun(body, '`') + 1);
    boolean pad = body.startsWith("`") || body.endsWith("`")
        || body.length() > 1 && body.startsWith(" ") && body.endsWith(" ") && !body.isBlank();
    String inner = pad ? " " + body + " " : body;
    return fence + inner.replace("|", "\\|") + fence;
  }

  /**
   * Formats text as a fenced code block.
   *
   * @param text the code; a final line break is added when missing
   * @param language the info string, such as {@code java} or {@code yaml}
   * @return the fenced block, ending with a line break
   */
  static String fence(String text, String language) {
    String fence = "`".repeat(Math.max(3, longestRun(text, '`') + 1));
    String body = text.endsWith("\n") ? text : text + "\n";
    return fence + language + "\n" + body + fence + "\n";
  }

  /**
   * Returns the anchor GitHub gives a heading.
   *
   * @param heading the heading text, without Markdown markup
   * @return the anchor, without the leading {@code #}
   */
  static String anchor(String heading) {
    StringBuilder out = new StringBuilder(heading.length());
    for (int i = 0; i < heading.length(); i++) {
      char c = Character.toLowerCase(heading.charAt(i));
      if (Character.isLetterOrDigit(c) || c == '-' || c == '_') {
        out.append(c);
      } else if (c == ' ') {
        out.append('-');
      }
    }
    return out.toString();
  }

  private static int blockMarker(String text, int at) {
    char c = text.charAt(at);
    if (c == '#' || c == '>' || c == '=') {
      return at;
    }
    if (c == '-' || c == '+') {
      boolean marker = at + 1 >= text.length() || text.charAt(at + 1) == ' ' || text.charAt(at + 1) == c;
      return marker ? at : -1;
    }
    int end = at;
    while (end < text.length() && Character.isDigit(text.charAt(end))) {
      end++;
    }
    boolean ordered = end > at && end < text.length() && (text.charAt(end) == '.' || text.charAt(end) == ')');
    return ordered ? end : -1;
  }

  private static String oneLine(String text) {
    return text.strip().replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ');
  }

  private static int longestRun(String text, char c) {
    int longest = 0;
    int run = 0;
    for (int i = 0; i < text.length(); i++) {
      run = text.charAt(i) == c ? run + 1 : 0;
      longest = Math.max(longest, run);
    }
    return longest;
  }
}
