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
      return c == '}' || c == '`' || c == '>' || c == ']';
    }
    return false;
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
    if (first.kind() != ProseKind.LINE_COMMENT || second.kind() != ProseKind.LINE_COMMENT) {
      return false;
    }
    int from = first.sourceEnd(first.text().length());
    int to = second.sourceStart(0);
    return blankGap(source, from, to) && lineBreaks(source, from, to) == 1;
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
