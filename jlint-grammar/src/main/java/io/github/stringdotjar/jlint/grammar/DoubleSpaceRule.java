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
import java.util.List;

/**
 * Reports two or more spaces in a row inside a sentence.
 *
 * <p>Spaces at the very start or end of a piece of prose are indentation and are ignored. The extracted prose
 * already folds a run of blanks into one space, so the rule counts the spaces in the source between two words. A gap
 * is only reported when the source really holds nothing but spaces there. A line break that the prose turned into
 * a space, markup that sits between the words, and aligned columns (a word on the neighboring line starts at the
 * same column) are not double spaces. With the {@code allow-after-period} option, two spaces after a
 * sentence-ending period are accepted for writers who prefer that style.
 *
 * <p>The fix collapses the run into a single space.
 */
public final class DoubleSpaceRule extends ProseRule {

  private static final RuleMeta META = RuleMeta.builder("double-space")
      .category(Category.GRAMMAR)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.INFO)
      .summary("Flags two or more spaces in a row inside a sentence.")
      .description("""
          Finds runs of spaces between words in comments and documentation. Indentation at the start of a line is \
          not reported. The automatic fix replaces the run with a single space.""")
      .option(OptionSpec.bool("allow-after-period", false,
          "Accept exactly two spaces after a period, question mark or exclamation mark."))
      .example(CodeExample.bad("""
          /** Returns the size  of the queue. */
          int size() {
            return 0;
          }
          """, "There are two spaces between size and of."))
      .example(CodeExample.good("""
          /** Returns the size of the queue. */
          int size() {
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
    boolean allowAfterPeriod = context.options().bool("allow-after-period");
    for (Prose piece : prose) {
      String text = piece.text();
      int n = text.length();
      int i = 0;
      while (i < n) {
        if (text.charAt(i) != ' ') {
          i++;
          continue;
        }
        int end = i;
        while (end < n && text.charAt(end) == ' ') {
          end++;
        }
        if (i > 0 && end < n) {
          check(context, piece, i, end, allowAfterPeriod);
        }
        i = end;
      }
    }
  }

  private static void check(RuleContext context, Prose piece, int from, int to, boolean allowAfterPeriod) {
    String source = context.source();
    String text = piece.text();
    int start = piece.sourceStart(from);
    int stop = piece.sourceStart(to);
    int end = start;
    while (end < stop && source.charAt(end) == ' ') {
      end++;
    }
    if (end != stop || stop - start < 2) {
      return;
    }
    boolean afterPeriod = ".!?".indexOf(text.charAt(from - 1)) >= 0 && stop - start == 2;
    if (allowAfterPeriod && afterPeriod || aligned(source, start, stop)) {
      return;
    }
    context.report("Use a single space instead of " + (stop - start) + " spaces.", start, stop,
        Fix.of("Collapse the spaces.", TextEdit.replace(start, stop, " ")));
  }

  private static boolean aligned(String source, int start, int stop) {
    int lineStart = source.lastIndexOf('\n', start) + 1;
    int column = stop - lineStart;
    int above = source.lastIndexOf('\n', lineStart - 2) + 1;
    int below = source.indexOf('\n', stop);
    return lineStart > 0 && columnStarts(source, above, lineStart - 1, column)
        || below >= 0 && columnStarts(source, below + 1, lineEnd(source, below + 1), column);
  }

  private static boolean columnStarts(String source, int lineStart, int lineEnd, int column) {
    int at = lineStart + column;
    String line = source.substring(lineStart, lineEnd).stripLeading();
    boolean comment = line.startsWith("//") || line.startsWith("*");
    return comment && column > 0 && at < lineEnd && source.charAt(at) != ' ' && source.charAt(at - 1) == ' '
        && source.charAt(at) != '\t';
  }

  private static int lineEnd(String source, int from) {
    int end = source.indexOf('\n', from);
    return end < 0 ? source.length() : end;
  }

}
