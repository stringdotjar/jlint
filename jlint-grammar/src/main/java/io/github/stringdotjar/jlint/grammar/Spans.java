/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.RuleContext;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Small helpers shared by the grammar rules for mapping prose back to the source text safely.
 *
 * <p>Prose is cleaned text, so a word in the prose is not always spelled the same way in the source. Rules use these
 * helpers to check that a range really is copied one to one before they offer an automatic fix, and that two words
 * are only separated by blanks in the source, so that a word hidden behind removed markup is never glued to its
 * neighbor.
 */
final class Spans {

  private Spans() {}

  /**
   * Tells whether a range of the prose text appears unchanged in the source.
   *
   * @param source the source text
   * @param prose the prose
   * @param start the first text index of the range
   * @param end the exclusive end text index of the range
   * @return {@code true} if the source holds exactly the same characters at the mapped offsets
   */
  static boolean verbatim(String source, Prose prose, int start, int end) {
    int from = prose.sourceStart(start);
    int to = prose.sourceEnd(end);
    return end > start && to - from == end - start && to <= source.length()
        && source.regionMatches(from, prose.text(), start, end - start);
  }

  /**
   * Tells whether the source between two offsets holds nothing but blanks and comment decoration.
   *
   * @param source the source text
   * @param from the first offset
   * @param to the exclusive end offset
   * @return {@code true} if every character is whitespace, an asterisk or a slash
   */
  static boolean blankGap(String source, int from, int to) {
    if (from > to || to > source.length()) {
      return false;
    }
    for (int i = from; i < to; i++) {
      char c = source.charAt(i);
      if (!Character.isWhitespace(c) && c != '*' && c != '/') {
        return false;
      }
    }
    return true;
  }

  /**
   * Counts the line breaks in a source range.
   *
   * @param source the source text
   * @param from the first offset
   * @param to the exclusive end offset
   * @return the number of line feed characters
   */
  static int lineBreaks(String source, int from, int to) {
    int count = 0;
    for (int i = from; i < to; i++) {
      if (source.charAt(i) == '\n') {
        count++;
      }
    }
    return count;
  }

  /**
   * Tells whether inline markup or code ends right before an offset, which means that the prose there continues a
   * sentence that started earlier.
   *
   * <p>The walk goes backwards over blanks and comment decoration. It stops at the opening of the comment, so code
   * before the comment is never mistaken for markup.
   *
   * @param source the source text
   * @param offset the offset of the first character of the word
   * @return {@code true} if the closest visible character is a closing brace, a backtick, a greater-than sign or a
   *     closing bracket
   */
  static boolean markupBefore(String source, int offset) {
    for (int j = Math.min(offset, source.length()) - 1; j >= 0; j--) {
      char c = source.charAt(j);
      if (c == '/' && j + 1 < source.length() && (source.charAt(j + 1) == '*' || source.charAt(j + 1) == '/')) {
        return false;
      }
      if (Character.isWhitespace(c) || c == '*' || c == '/') {
        continue;
      }
      if (c == '>' && j >= 2 && source.regionMatches(true, j - 2, "<p>", 0, 3)) {
        return false;
      }
      return c == '}' || c == '`' || c == '>' || c == ']';
    }
    return false;
  }

  /**
   * Tells whether an offset lies inside an inline tag such as {@code {@link Foo#bar}} or inside the brackets of a
   * Markdown link, so that a word there is a name or a label and not the start of a sentence.
   *
   * <p>The walk goes backwards on the same line. A closing brace or bracket on the way means that the offset is
   * outside, an opening {@code {@} or bracket means that it is inside.
   *
   * @param source the source text
   * @param offset the offset of the first character of the word
   * @return {@code true} if an inline tag or link opened and was not closed before the offset
   */
  static boolean insideInline(String source, int offset) {
    for (int j = Math.min(offset, source.length()) - 1; j >= 0; j--) {
      char c = source.charAt(j);
      if (c == '\n') {
        return false;
      }
      if (c == '}' || c == ']') {
        return false;
      }
      if (c == '{' && j + 1 < source.length() && source.charAt(j + 1) == '@' || c == '[') {
        return true;
      }
    }
    return false;
  }

  /**
   * Tells whether an offset starts a list item in Markdown, so that the word there may start in lowercase.
   *
   * @param source the source text
   * @param offset the offset of the first character of the word
   * @return {@code true} if only a list marker such as {@code -}, {@code *}, {@code +} or {@code 1.} and comment
   *     decoration lie between the start of the line and the offset
   */
  static boolean listItemStart(String source, int offset) {
    int lineStart = source.lastIndexOf('\n', Math.min(offset, source.length()) - 1) + 1;
    String before = decorationFree(source.substring(lineStart, offset)).stripLeading();
    int i = 0;
    int n = before.length();
    if (n > 0 && "-*+".indexOf(before.charAt(0)) >= 0) {
      i = 1;
    } else {
      while (i < n && i < 9 && Character.isDigit(before.charAt(i))) {
        i++;
      }
      if (i == 0 || i >= n || before.charAt(i) != '.' && before.charAt(i) != ')') {
        return false;
      }
      i++;
    }
    return i < n && before.substring(i).isBlank();
  }

  /**
   * Tells whether the text at an offset belongs to a list item, a table cell, a heading or a similar block that
   * holds a fragment instead of a full sentence.
   *
   * <p>The walk goes backwards line by line to the start of the paragraph and looks at its markup. In HTML, an
   * opened list item, cell, term, definition or heading that is not closed again counts. In Markdown, a line that
   * starts a list item, a table row, a heading or a quote counts.
   *
   * @param source the source text
   * @param offset the offset of the first character of the text
   * @return {@code true} if the offset sits in a block that does not need terminal punctuation
   */
  static boolean fragmentBlock(String source, int offset) {
    int at = Math.min(offset, source.length());
    int lineStart = source.lastIndexOf('\n', at - 1) + 1;
    String own = decorationFree(source.substring(lineStart, at)).stripLeading();
    StringBuilder block = new StringBuilder(own);
    while (lineStart > 0) {
      int prevStart = source.lastIndexOf('\n', lineStart - 2) + 1;
      String raw = source.substring(prevStart, lineStart - 1);
      String line = decorationFree(raw);
      if (line.isBlank()) {
        break;
      }
      block.insert(0, line.stripLeading() + "\n");
      if (raw.contains("/*")) {
        break;
      }
      lineStart = prevStart;
    }
    if (own.startsWith("#") || own.startsWith("|")) {
      return true;
    }
    for (String line : block.toString().split("\n", -1)) {
      if (listMarker(line) || line.startsWith("> ")) {
        return true;
      }
    }
    return htmlFragment(block.toString());
  }

  /**
   * Tells whether inline markup that the prose hides starts right after an offset.
   *
   * <p>Inserting text there would land in front of the hidden markup instead of at the end of the sentence, so
   * automatic fixes must not do it. The walk skips blanks and comment decoration.
   *
   * @param source the source text
   * @param offset the offset right after the last visible character
   * @return {@code true} if the next visible source character opens an inline tag, a code span or a link
   */
  static boolean markupAfter(String source, int offset) {
    int n = source.length();
    int i = offset;
    while (i < n && (Character.isWhitespace(source.charAt(i)) || source.charAt(i) == '*' && !closes(source, i))) {
      i++;
    }
    if (i >= n) {
      return false;
    }
    char c = source.charAt(i);
    if (c == '{') {
      return i + 1 < n && source.charAt(i + 1) == '@';
    }
    if (c == '`' || c == '[') {
      return true;
    }
    if (c != '<') {
      return false;
    }
    int end = i + 1;
    while (end < n && Character.isLetter(source.charAt(end))) {
      end++;
    }
    String name = source.substring(i + 1, end).toLowerCase(Locale.ROOT);
    return Set.of("code", "b", "i", "a", "em", "strong", "tt", "kbd", "samp", "var", "span", "cite", "q", "abbr",
        "u", "s", "sub", "sup").contains(name);
  }

  private static boolean closes(String source, int index) {
    return index + 1 < source.length() && source.charAt(index + 1) == '/';
  }

  /**
   * Tells whether the line comment that holds a prose starts after code on its line.
   *
   * <p>Such a trailing comment is usually a short label for the code before it, not a sentence.
   *
   * @param source the source text
   * @param offset the source offset of the first character of the prose
   * @return {@code true} if something other than blanks stands before the comment delimiter on that line
   */
  static boolean trailingComment(String source, int offset) {
    int lineStart = source.lastIndexOf('\n', Math.min(offset, source.length()) - 1) + 1;
    String before = source.substring(lineStart, Math.min(offset, source.length())).stripLeading();
    return !before.isEmpty() && !before.startsWith("//") && !before.startsWith("/*") && !before.startsWith("*");
  }

  /**
   * Tells whether the second prose is the next line of the same comment run as the first one.
   *
   * <p>Several line comments in a row are one paragraph, so a sentence may continue from one to the next.
   *
   * @param source the source text
   * @param first the earlier prose
   * @param second the later prose
   * @return {@code true} if both are line comments on neighboring lines
   */
  static boolean continues(String source, Prose first, Prose second) {
    if (first.kind() != ProseKind.LINE_COMMENT || second.kind() != ProseKind.LINE_COMMENT
        || trailingComment(source, first.sourceStart(0)) || trailingComment(source, second.sourceStart(0))) {
      return false;
    }
    int from = first.sourceEnd(first.text().length());
    int to = second.sourceStart(0);
    return blankGap(source, from, to) && lineBreaks(source, from, to) == 1;
  }

  private static String decorationFree(String line) {
    String s = line.stripLeading();
    if (s.startsWith("///")) {
      int i = 0;
      while (i < s.length() && s.charAt(i) == '/') {
        i++;
      }
      return s.substring(i);
    }
    if (s.startsWith("//")) {
      return s.substring(2);
    }
    if (s.startsWith("/**")) {
      return s.substring(3);
    }
    if (s.startsWith("/*")) {
      return s.substring(2);
    }
    if (s.startsWith("*") && !s.startsWith("*/")) {
      return s.substring(1);
    }
    return s;
  }

  private static boolean listMarker(String line) {
    int n = line.length();
    if (n >= 2 && "-*+".indexOf(line.charAt(0)) >= 0 && line.charAt(1) == ' ') {
      return true;
    }
    int i = 0;
    while (i < n && i < 9 && Character.isDigit(line.charAt(i))) {
      i++;
    }
    return i > 0 && i + 1 < n && (line.charAt(i) == '.' || line.charAt(i) == ')') && line.charAt(i + 1) == ' ';
  }

  private static boolean htmlFragment(String text) {
    int open = -1;
    int close = -1;
    int lt = text.indexOf('<');
    while (lt >= 0) {
      int end = lt + 1;
      boolean closing = end < text.length() && text.charAt(end) == '/';
      if (closing) {
        end++;
      }
      int nameEnd = end;
      while (nameEnd < text.length() && Character.isLetterOrDigit(text.charAt(nameEnd))) {
        nameEnd++;
      }
      String name = text.substring(end, nameEnd).toLowerCase(Locale.ROOT);
      boolean item = name.equals("li") || name.equals("td") || name.equals("th") || name.equals("dt")
          || name.equals("dd") || name.equals("caption") || name.length() == 2 && name.charAt(0) == 'h'
              && name.charAt(1) >= '1' && name.charAt(1) <= '6';
      boolean block = name.equals("ul") || name.equals("ol") || name.equals("table") || name.equals("dl")
          || name.equals("p") || name.equals("pre") || name.equals("blockquote");
      if (closing && (item || block) || !closing && (block && !name.equals("ul") && !name.equals("ol"))) {
        close = lt;
      } else if (!closing && item) {
        open = lt;
      }
      lt = text.indexOf('<', lt + 1);
    }
    return open > close;
  }

  /**
   * Reads the prose kinds an option lists.
   *
   * @param names the configured names, such as {@code JAVADOC_SUMMARY}
   * @return the matching kinds; names that are not prose kinds are ignored
   */
  static Set<ProseKind> kinds(List<String> names) {
    Set<ProseKind> kinds = EnumSet.noneOf(ProseKind.class);
    for (String name : names) {
      for (ProseKind kind : ProseKind.values()) {
        if (kind.name().equalsIgnoreCase(name.strip().replace('-', '_'))) {
          kinds.add(kind);
        }
      }
    }
    return kinds;
  }

  /**
   * Tells whether the context language is English.
   *
   * @param context the rule context
   * @return {@code true} for {@code en}, {@code en-US}, {@code en_GB} and similar tags
   */
  static boolean english(RuleContext context) {
    String tag = context.settings().language();
    return tag.regionMatches(true, 0, "en", 0, 2)
        && (tag.length() == 2 || tag.charAt(2) == '-' || tag.charAt(2) == '_');
  }

  /**
   * Tells whether the context language is American English, the only language the spelling dictionary covers.
   *
   * @param context the rule context
   * @return {@code true} for {@code en-US} written with a dash or an underscore, in any letter case
   */
  static boolean americanEnglish(RuleContext context) {
    String tag = context.settings().language();
    return tag.length() == 5 && tag.regionMatches(true, 0, "en", 0, 2)
        && (tag.charAt(2) == '-' || tag.charAt(2) == '_') && tag.regionMatches(true, 3, "US", 0, 2);
  }
}
