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
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Checks that documentation sentences end with a period, question mark or exclamation mark.
 *
 * <p>The {@code kinds} option picks which prose is checked. The default is {@code [JAVADOC_SUMMARY, JAVADOC_BODY]}.
 * A paragraph that ends with a colon is accepted in the body, because it introduces a list or an example. The tags
 * {@code @see}, {@code @since}, {@code @version}, {@code @author} and {@code @serial} hold names and numbers, so
 * their descriptions are never checked. Prose with fewer words than the {@code min-words} option is skipped, since
 * a short label or list item is not a sentence, and so is prose that ends in a link or a path.
 *
 * <p>The last words of a list item, table cell, heading or Markdown quote are never reported, because those are
 * labels and not sentences, and neither is a comment that trails code on its line. The fix adds a period after the
 * last character, and is only offered when the next source character is a blank or the end of the comment and no
 * inline code or link follows that the prose hides.
 */
public final class SentenceEndRule extends ProseRule {

  private static final Set<String> NAME_TAGS = Set.of("see", "since", "version", "author", "serial", "serialField",
      "serialData", "hidden", "index", "uses", "provides");

  private static final RuleMeta META = RuleMeta.builder("sentence-end")
      .category(Category.GRAMMAR)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Checks that documentation sentences end with terminal punctuation.")
      .description("""
          Reports documentation text that ends without a period, question mark or exclamation mark. The kinds \
          option chooses which prose is checked, and short fragments below min-words are ignored. The automatic fix \
          appends a period when that is safe.""")
      .option(OptionSpec.stringList("kinds", List.of("JAVADOC_SUMMARY", "JAVADOC_BODY"),
          "The kinds of prose to check: JAVADOC_SUMMARY, JAVADOC_BODY, TAG_DESCRIPTION, LINE_COMMENT, BLOCK_COMMENT."))
      .option(OptionSpec.integer("min-words", 3,
          "Prose with fewer words than this is treated as a label and is not checked."))
      .example(CodeExample.bad("""
          /** Returns the number of items in the list */
          int count() {
            return 0;
          }
          """, "The summary has no period at the end."))
      .example(CodeExample.good("""
          /**
           * Returns the number of items in the list.
           *
           * <p>The list may be empty, so the result can be zero.
           */
          int count() {
            return 0;
          }
          """))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  void check(RuleContext context, List<Prose> prose) {
    Set<ProseKind> kinds = Spans.kinds(context.options().stringList("kinds"));
    int minWords = context.options().integer("min-words");
    String source = context.source();
    for (int p = 0; p < prose.size(); p++) {
      Prose piece = prose.get(p);
      if (!kinds.contains(piece.kind()) || piece.tag() != null && NAME_TAGS.contains(piece.tag())
          || piece.kind() == ProseKind.LINE_COMMENT && Spans.trailingComment(source, piece.sourceStart(0))) {
        continue;
      }
      @Nullable Prose next = p + 1 < prose.size() ? prose.get(p + 1) : null;
      if (next != null && Spans.continues(source, piece, next)) {
        continue;
      }
      checkPiece(context, piece, minWords);
    }
  }

  private static void checkPiece(RuleContext context, Prose piece, int minWords) {
    String text = piece.text();
    int end = text.length();
    while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) {
      end--;
    }
    int tokenStart = end;
    while (tokenStart > 0 && !Character.isWhitespace(text.charAt(tokenStart - 1))) {
      tokenStart--;
    }
    if (end == 0 || words(text, end) < minWords || noLetters(text, tokenStart, end)) {
      return;
    }
    int last = end;
    while (last > 0 && ")\"'\u2019]*".indexOf(text.charAt(last - 1)) >= 0) {
      last--;
    }
    if (last == 0) {
      return;
    }
    char c = text.charAt(last - 1);
    if (c == '.' || c == '!' || c == '?' || c == ':' && piece.kind() != ProseKind.JAVADOC_SUMMARY) {
      return;
    }
    int slash = text.indexOf('/', tokenStart);
    String source = context.source();
    if (slash >= 0 && slash < end || Spans.fragmentBlock(source, piece.sourceStart(tokenStart))) {
      return;
    }
    Fix fix = null;
    int at = piece.sourceEnd(end);
    boolean safeNext = at >= source.length() || Character.isWhitespace(source.charAt(at)) || source.charAt(at) == '*'
        || source.charAt(at) == '<';
    if (safeNext && !Spans.markupAfter(source, at) && Spans.verbatim(source, piece, end - 1, end)) {
      fix = Fix.of("Add a period.", TextEdit.insert(at, "."));
    }
    context.report("The text should end with a period, question mark or exclamation mark.",
        piece.sourceStart(tokenStart), at, fix);
  }

  private static int words(String text, int end) {
    int count = 0;
    boolean letters = false;
    for (int i = 0; i <= end; i++) {
      if (i == end || Character.isWhitespace(text.charAt(i))) {
        if (letters) {
          count++;
        }
        letters = false;
      } else if (Character.isLetter(text.charAt(i))) {
        letters = true;
      }
    }
    return count;
  }

  private static boolean noLetters(String text, int start, int end) {
    for (int i = start; i < end; i++) {
      if (Character.isLetter(text.charAt(i))) {
        return false;
      }
    }
    return true;
  }
}
