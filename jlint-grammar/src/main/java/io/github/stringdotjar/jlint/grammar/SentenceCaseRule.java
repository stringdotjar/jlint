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
import io.github.stringdotjar.jlint.api.ProseKind;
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
 * Checks that sentences in prose start with a capital letter.
 *
 * <p>By default only the summary and body of documentation comments are checked, which is the {@code kinds} option
 * {@code [JAVADOC_SUMMARY, JAVADOC_BODY]}. Add {@code LINE_COMMENT} or {@code BLOCK_COMMENT} to check ordinary
 * comments as well. Tag descriptions such as the text after {@code @param} are left alone by default, because
 * lowercase is the usual style there.
 *
 * <p>The rule only reports a plain lowercase word. It never reports a word that starts with a digit or a quote, a
 * word with capitals inside (such as {@code iOS} or {@code camelCase}), a word with code characters in it, a name
 * that appears in the file, a word listed in the {@code words} option or in the shared {@code grammar.words}
 * setting, a word inside a link or an inline tag, the first word of a list item, a comment that trails code on
 * its line, or a sentence that continues after inline code or a link. A sentence starts at the beginning of a
 * piece of prose or after a period, question mark or exclamation mark. Common abbreviations such as "e.g." and
 * "etc." do not end a sentence.
 *
 * <p>The fix turns the first letter into a capital.
 */
public final class SentenceCaseRule extends ProseRule {

  private static final Set<String> ABBREVIATIONS = Set.of("eg", "ie", "etc", "vs", "cf", "approx", "resp", "fig", "eq",
      "mr", "mrs", "ms", "dr", "st", "inc", "ltd", "jr", "sr", "vol", "ed", "dept", "est", "al", "ca", "viz");

  private static final RuleMeta META = RuleMeta.builder("sentence-case")
      .category(Category.GRAMMAR)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Checks that sentences in comments start with a capital letter.")
      .description("""
          Reports a sentence that starts with a lowercase word. Documentation comments are checked by default; add \
          LINE_COMMENT or BLOCK_COMMENT to the kinds option to check ordinary comments too. Words that look like \
          code, names used in the file and words from the words option are never reported. The automatic fix \
          capitalizes the first letter.""")
      .option(OptionSpec.stringList("kinds", List.of("JAVADOC_SUMMARY", "JAVADOC_BODY"),
          "The kinds of prose to check: JAVADOC_SUMMARY, JAVADOC_BODY, TAG_DESCRIPTION, LINE_COMMENT, BLOCK_COMMENT."))
      .option(OptionSpec.stringList("words", List.of(),
          "Lowercase words that may start a sentence, such as product names written in lowercase."))
      .example(CodeExample.bad("""
          /**
           * Returns the number of items. the list is never null.
           */
          int count() {
            return 0;
          }
          """, "The second sentence starts with a lowercase letter."))
      .example(CodeExample.good("""
          /**
           * Returns the number of items. The list is never null.
           *
           * @return the count, which is never negative
           */
          int count() {
            return 0;
          }
          """, "Tag descriptions may start in lowercase."))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  void check(RuleContext context, List<Prose> prose) {
    Set<ProseKind> kinds = Spans.kinds(context.options().stringList("kinds"));
    Set<String> words = new HashSet<>(context.options().stringList("words"));
    words.addAll(context.settings().words());
    Names names = new Names(context);
    String source = context.source();
    @Nullable Prose previous = null;
    for (Prose piece : prose) {
      if (kinds.contains(piece.kind()) && !trailing(source, piece)) {
        boolean continued =
            previous != null && Spans.continues(source, previous, piece) && !endsSentence(previous.text());
        checkPiece(context, piece, continued, words, names);
      }
      previous = piece;
    }
  }

  private static boolean trailing(String source, Prose piece) {
    return piece.kind() == ProseKind.LINE_COMMENT && Spans.trailingComment(source, piece.sourceStart(0));
  }

  private static void checkPiece(RuleContext context, Prose piece, boolean continued, Set<String> words,
      Names names) {
    String text = piece.text();
    int n = text.length();
    boolean atStart = !continued;
    int i = 0;
    while (i < n) {
      if (Character.isWhitespace(text.charAt(i))) {
        i++;
        continue;
      }
      int end = i;
      while (end < n && !Character.isWhitespace(text.charAt(end))) {
        end++;
      }
      if (atStart) {
        candidate(context, piece, i, end, words, names);
      }
      atStart = endsSentence(text, i, end);
      i = end;
    }
  }

  private static void candidate(RuleContext context, Prose piece, int start, int end, Set<String> words,
      Names names) {
    String text = piece.text();
    char first = text.charAt(start);
    if (first < 'a' || first > 'z') {
      return;
    }
    int coreEnd = end;
    while (coreEnd > start && ",;:.!?)\"'\u2019]".indexOf(text.charAt(coreEnd - 1)) >= 0) {
      coreEnd--;
    }
    if (coreEnd - start < 2 || !plainLowercase(text, start, coreEnd)) {
      return;
    }
    String core = text.substring(start, coreEnd);
    String source = context.source();
    int at = piece.sourceStart(start);
    if (words.contains(core) || Spans.markupBefore(source, at) || Spans.insideInline(source, at)
        || Spans.listItemStart(source, at) || names.has(core)) {
      return;
    }
    Fix fix = null;
    if (Spans.verbatim(context.source(), piece, start, start + 1)) {
      String capital = String.valueOf(Character.toUpperCase(first));
      fix = Fix.of("Capitalize the first letter.",
          TextEdit.replace(piece.sourceStart(start), piece.sourceEnd(start + 1), capital));
    }
    context.report("A sentence should start with a capital letter.", piece.sourceStart(start),
        piece.sourceEnd(start + 1), fix);
  }

  private static boolean plainLowercase(String text, int start, int end) {
    for (int i = start; i < end; i++) {
      char c = text.charAt(i);
      boolean inner = i > start && i + 1 < end;
      if (!(c >= 'a' && c <= 'z') && !(inner && (c == '\'' || c == '\u2019' || c == '-'))) {
        return false;
      }
    }
    return true;
  }

  private static boolean endsSentence(String text) {
    int end = text.length();
    while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) {
      end--;
    }
    int start = end;
    while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
      start--;
    }
    return start < end && endsSentence(text, start, end);
  }

  private static boolean endsSentence(String text, int start, int end) {
    int last = end;
    while (last > start && ")\"'\u2019\u201D]".indexOf(text.charAt(last - 1)) >= 0) {
      last--;
      if (")\"\u201D]".indexOf(text.charAt(last)) >= 0) {
        return false;
      }
    }
    if (last <= start) {
      return false;
    }
    char c = text.charAt(last - 1);
    if (c != '.' && c != '!' && c != '?') {
      return false;
    }
    if (c == '.' && last - 1 > start && text.charAt(last - 2) == '.') {
      return false;
    }
    if (c != '.') {
      return true;
    }
    int wordEnd = last - 1;
    if (wordEnd - start == 1 && Character.isLetter(text.charAt(start))) {
      return false;
    }
    for (int i = start; i < wordEnd; i++) {
      if (text.charAt(i) == '.') {
        return false;
      }
    }
    int wordStart = start;
    while (wordStart < wordEnd && "(\"'\u2018\u201C[".indexOf(text.charAt(wordStart)) >= 0) {
      wordStart++;
    }
    return !ABBREVIATIONS.contains(text.substring(wordStart, wordEnd).toLowerCase(Locale.ROOT));
  }

  private static final class Names {

    private final RuleContext context;
    private @Nullable FileNames names;

    Names(RuleContext context) {
      this.context = context;
    }

    boolean has(String name) {
      if (names == null) {
        names = FileNames.of(context.compilationUnit());
      }
      return names.has(name);
    }
  }
}
