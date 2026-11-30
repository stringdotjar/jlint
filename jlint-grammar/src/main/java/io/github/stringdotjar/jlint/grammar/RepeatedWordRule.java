/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reports a word that is accidentally written twice in a row, such as "the the".
 *
 * <p>The comparison ignores letter case and works across line breaks, so a word that ends one comment line and
 * starts the next is caught too. A few pairs are real English and are allowed by default, for example "that that"
 * and "had had"; the {@code allow} option changes the list. The fix deletes the second copy together with the
 * blanks in front of it.
 *
 * <p>A pair that differs in letter case in more than the first letter, such as "an AN" where AN is an acronym or a
 * name, is not a repeat. Only plain words next to each other are compared. A word followed by punctuation, a number, an identifier or
 * anything hidden behind removed markup never counts as a repeat, because those are almost always intended.
 */
public final class RepeatedWordRule extends ProseRule {

  private static final RuleMeta META = RuleMeta.builder("repeated-word")
      .category(Category.GRAMMAR)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Flags a word that is repeated twice in a row.")
      .description("""
          Finds accidental repeats such as "the the" in comments and documentation. Letter case is ignored and a \
          repeat across a line break counts. Pairs that are valid English, like "that that" and "had had", can be \
          listed in the allow option. The automatic fix removes the second copy.""")
      .option(OptionSpec.stringList("allow", List.of("that that", "had had", "bye bye", "so so", "no no", "ha ha"),
          "Pairs of words that may repeat, written in lowercase with a single space, such as \"that that\"."))
      .example(CodeExample.bad("""
          /** Returns the the size of the queue. */
          int size() {
            return 0;
          }
          """, "The word the is written twice."))
      .example(CodeExample.good("""
          /** Returns the size of the queue. */
          int size() {
            return 0;
          }
          """))
      .example(CodeExample.good("""
          // Make sure that that value is never negative.
          int clamp(int value) {
            return Math.max(0, value);
          }
          """, "The pair that that is allowed by default."))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  void check(RuleContext context, List<Prose> prose) {
    Set<String> allowed = new HashSet<>();
    for (String pair : context.options().stringList("allow")) {
      allowed.add(pair.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " "));
    }
    String source = context.source();
    for (Prose piece : prose) {
      String text = piece.text();
      int n = text.length();
      int firstStart = -1;
      int firstEnd = -1;
      int i = 0;
      while (i < n) {
        if (Character.isWhitespace(text.charAt(i))) {
          i++;
          continue;
        }
        int tokenEnd = i;
        while (tokenEnd < n && !Character.isWhitespace(text.charAt(tokenEnd))) {
          tokenEnd++;
        }
        int wordEnd = i;
        while (wordEnd < tokenEnd && isWordChar(text, wordEnd, tokenEnd)) {
          wordEnd++;
        }
        boolean plainFirst = wordEnd == tokenEnd;
        boolean plainSecond = wordEnd - i > 1 && onlyPunctuation(text, wordEnd, tokenEnd);
        if (firstStart >= 0 && plainSecond && wordEnd - i == firstEnd - firstStart
            && text.regionMatches(true, firstStart, text, i, wordEnd - i) && lineBreaks(text, firstEnd, i) <= 1) {
          String pair = text.substring(firstStart, firstEnd).toLowerCase(Locale.ROOT) + " "
              + text.substring(i, wordEnd).toLowerCase(Locale.ROOT);
          int gapFrom = piece.sourceEnd(firstEnd);
          int gapTo = piece.sourceStart(i);
          if (!allowed.contains(pair) && Spans.blankGap(source, gapFrom, gapTo)
              && !acronymVersus(text, firstStart, firstEnd, i, wordEnd)) {
            report(context, piece, firstStart, firstEnd, i, wordEnd);
          }
        }
        if (plainFirst && tokenEnd - i > 1) {
          firstStart = i;
          firstEnd = tokenEnd;
        } else {
          firstStart = -1;
        }
        i = tokenEnd;
      }
    }
  }

  private static void report(RuleContext context, Prose piece, int firstStart, int firstEnd, int secondStart,
      int secondEnd) {
    String word = piece.text().substring(secondStart, secondEnd);
    int start = piece.sourceStart(firstStart);
    int end = piece.sourceEnd(secondEnd);
    Fix fix = null;
    if (Spans.verbatim(context.source(), piece, secondStart, secondEnd)) {
      fix = Fix.of("Remove the repeated word.", TextEdit.delete(piece.sourceEnd(firstEnd), end));
    }
    context.report("The word '" + word.toLowerCase(Locale.ROOT) + "' is repeated.", start, end, fix);
  }

  private static boolean acronymVersus(String text, int firstStart, int firstEnd, int secondStart, int secondEnd) {
    if (text.regionMatches(firstStart, text, secondStart, secondEnd - secondStart)) {
      return false;
    }
    return capitals(text, firstStart, firstEnd) > 1 || capitals(text, secondStart, secondEnd) > 1;
  }

  private static int capitals(String text, int from, int to) {
    int count = 0;
    for (int i = from; i < to; i++) {
      if (Character.isUpperCase(text.charAt(i))) {
        count++;
      }
    }
    return count;
  }

  private static boolean isWordChar(String text, int index, int limit) {
    char c = text.charAt(index);
    if (Character.isLetter(c)) {
      return true;
    }
    return (c == '\'' || c == '\u2019') && index + 1 < limit && Character.isLetter(text.charAt(index + 1));
  }

  private static boolean onlyPunctuation(String text, int from, int to) {
    for (int i = from; i < to; i++) {
      char c = text.charAt(i);
      if (".,;:!?)\"'\u2019]".indexOf(c) < 0) {
        return false;
      }
    }
    return true;
  }

  private static int lineBreaks(String text, int from, int to) {
    int count = 0;
    for (int i = from; i < to; i++) {
      if (text.charAt(i) == '\n') {
        count++;
      }
    }
    return count;
  }
}
