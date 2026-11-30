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
import org.jspecify.annotations.Nullable;

/**
 * Checks that "a" and "an" match the sound of the word after them, such as "an hour" and "a unit".
 *
 * <p>English picks the article by how the next word is spoken, not by how it is spelled. This rule knows the
 * common tricky cases (silent h, "unit", "user", "one", "European") and reads acronyms letter by letter by default,
 * so it accepts "an HTML" and "a URL". Words that people really do say both ways, like "herb" or "SQL", are never
 * reported. Words in camelCase, words with digits and anything that follows a function word such as "and" are
 * skipped, because the article is probably a variable or a label there. A capital "A" is only checked at the start
 * of a sentence.
 *
 * <p>The fix swaps the article and keeps its letter case. The rule only runs for English.
 */
public final class ArticleAgreementRule extends ProseRule {

  private static final RuleMeta META = RuleMeta.builder("article-agreement")
      .category(Category.GRAMMAR)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Checks that the article a or an matches the sound of the next word.")
      .description("""
          Reports "a hour" and "an unit" in comments and documentation. The choice depends on how the next word \
          sounds: "an hour" (silent h), "a unit" (the u sounds like y). Acronyms are read by the sound of their \
          first letter, so "an HTML" and "a URL" are fine. Debatable words are never reported. The automatic fix \
          swaps the article. Only English is supported.""")
      .option(OptionSpec.bool("acronyms-by-sound", true,
          "Judge acronyms such as HTML or URL by how their first letter is spoken. "
              + "When false, acronyms are not checked."))
      .option(OptionSpec.stringList("a-words", List.of(),
          "Extra words that take \"a\" even though the rule would expect \"an\", such as a project acronym "
              + "spoken as a word."))
      .option(OptionSpec.stringList("an-words", List.of(),
          "Extra words that take \"an\" even though the rule would expect \"a\"."))
      .example(CodeExample.bad("""
          /** Returns a hour of the day. */
          int hour() {
            return 0;
          }
          """, "Hour starts with a vowel sound, so it needs an."))
      .example(CodeExample.bad("""
          /** Creates an user account. */
          void createUser() {}
          """, "User starts with a consonant sound, so it needs a."))
      .example(CodeExample.good("""
          /** Returns an hour of the day, as a number from a unit interval. */
          double hour() {
            return 0;
          }
          """))
      .example(CodeExample.good("""
          // Parses an HTML page and returns a URL for each link.
          void crawl() {}
          """, "Acronyms follow the sound of their first letter."))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  boolean applies(RuleContext context) {
    return Spans.english(context);
  }

  @Override
  void check(RuleContext context, List<Prose> prose) {
    boolean byLetter = context.options().bool("acronyms-by-sound");
    Set<String> aWords = lower(context.options().stringList("a-words"));
    Set<String> anWords = lower(context.options().stringList("an-words"));
    String source = context.source();
    for (Prose piece : prose) {
      String text = piece.text();
      int n = text.length();
      int i = 0;
      boolean sentenceStart = true;
      while (i < n) {
        if (Character.isWhitespace(text.charAt(i))) {
          i++;
          continue;
        }
        int tokenEnd = i;
        while (tokenEnd < n && !Character.isWhitespace(text.charAt(tokenEnd))) {
          tokenEnd++;
        }
        int articleLength = tokenEnd - i;
        boolean article = (articleLength == 1 || articleLength == 2) && isArticle(text, i, tokenEnd);
        boolean upper = article && Character.isUpperCase(text.charAt(i));
        if (article && (!upper || sentenceStart)) {
          int next = tokenEnd;
          while (next < n && Character.isWhitespace(text.charAt(next))) {
            next++;
          }
          if (next < n && next > tokenEnd && Spans.blankGap(source, piece.sourceEnd(tokenEnd), piece.sourceStart(next))
              && Spans.lineBreaks(text, tokenEnd, next) <= 1) {
            examine(context, piece, i, tokenEnd, next, byLetter, aWords, anWords);
          }
        }
        char last = text.charAt(tokenEnd - 1);
        sentenceStart = last == '.' || last == '!' || last == '?';
        i = tokenEnd;
      }
    }
  }

  private static void examine(RuleContext context, Prose piece, int articleStart, int articleEnd, int wordStart,
      boolean byLetter, Set<String> aWords, Set<String> anWords) {
    String text = piece.text();
    int n = text.length();
    int end = wordStart;
    while (end < n && Character.isLetter(text.charAt(end))) {
      end++;
    }
    if (end == wordStart || !tailIsPlain(text, wordStart, end, n)) {
      return;
    }
    String word = text.substring(wordStart, end);
    String lower = word.toLowerCase(Locale.ROOT);
    boolean wantsAn;
    if (anWords.contains(lower)) {
      wantsAn = true;
    } else if (aWords.contains(lower)) {
      wantsAn = false;
    } else {
      @Nullable Boolean verdict = verdict(text, wordStart, end, word, lower, byLetter);
      if (verdict == null) {
        return;
      }
      wantsAn = verdict;
    }
    boolean isAn = articleEnd - articleStart == 2;
    if (wantsAn == isAn) {
      return;
    }
    String given = text.substring(articleStart, articleEnd);
    boolean capital = Character.isUpperCase(given.charAt(0));
    String right = wantsAn ? (capital ? "An" : "an") : (capital ? "A" : "a");
    Fix fix = null;
    if (Spans.verbatim(context.source(), piece, articleStart, articleEnd)) {
      fix = Fix.of("Use '" + right + "'.",
          TextEdit.replace(piece.sourceStart(articleStart), piece.sourceEnd(articleEnd), right));
    }
    context.report("Use '" + right + "' instead of '" + given + "' before '" + word + "'.",
        piece.sourceStart(articleStart), piece.sourceEnd(end), fix);
  }

  private static @Nullable Boolean verdict(String text, int start, int end, String word, String lower,
      boolean byLetter) {
    int length = end - start;
    if (length == 1) {
      boolean spelledOut = text.length() > end && (text.charAt(end) == '-' || text.charAt(end) == '.');
      return Character.isUpperCase(word.charAt(0)) || spelledOut ? ArticleSounds.letter(word.charAt(0)) : null;
    }
    String core = word;
    if (word.charAt(length - 1) == 's' && isUpperWord(word.substring(0, length - 1))) {
      core = word.substring(0, length - 1);
    }
    boolean camel = false;
    for (int i = 1; i < core.length(); i++) {
      if (Character.isUpperCase(core.charAt(i)) && Character.isLowerCase(core.charAt(i - 1))) {
        camel = true;
      }
    }
    if (camel || ArticleSounds.isFunctionWord(lower)) {
      return null;
    }
    if (isUpperWord(core) || ArticleSounds.knownAcronym(core)) {
      if (!byLetter) {
        return null;
      }
      return ArticleSounds.acronym(core, true);
    }
    return ArticleSounds.word(lower);
  }

  private static boolean tailIsPlain(String text, int wordStart, int wordEnd, int n) {
    if (wordEnd >= n) {
      return true;
    }
    char c = text.charAt(wordEnd);
    if (Character.isDigit(c) || c == '_' || c == '(' || c == '/' || c == '@' || c == '#' || c == '<') {
      return false;
    }
    if (c == '.') {
      if (wordEnd - wordStart == 1 && wordEnd + 2 < n && Character.isLetter(text.charAt(wordEnd + 1))
          && text.charAt(wordEnd + 2) == '.') {
        return true;
      }
      return wordEnd + 1 >= n || Character.isWhitespace(text.charAt(wordEnd + 1));
    }
    return true;
  }

  private static boolean isArticle(String text, int start, int end) {
    char first = text.charAt(start);
    if (end - start == 1) {
      return first == 'a' || first == 'A';
    }
    return (first == 'a' || first == 'A') && text.charAt(start + 1) == 'n';
  }

  private static boolean isUpperWord(String word) {
    int upper = 0;
    for (int i = 0; i < word.length(); i++) {
      char c = word.charAt(i);
      if (Character.isLowerCase(c)) {
        return false;
      }
      if (Character.isUpperCase(c)) {
        upper++;
      }
    }
    return upper >= 2;
  }

  private static Set<String> lower(List<String> words) {
    Set<String> out = new HashSet<>();
    for (String word : words) {
      out.add(word.strip().toLowerCase(Locale.ROOT));
    }
    return out;
  }
}
