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
 * <p>Spaces at the very start or end of a piece of prose are indentation and are ignored. A gap is only reported
 * when the source really contains those spaces: a line break that the prose turned into a space is not a double
 * space. With the {@code allow-after-period} option, two spaces after a sentence-ending period are accepted for
 * writers who prefer that style.
 *
 * <p>The fix collapses the run into a single space.
 */
public final class DoubleSpaceRule extends ProseRule {

  private static final RuleMeta META = RuleMeta.builder("double-space")
      .category(Category.GRAMMAR)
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
    String source = context.source();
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
        boolean inside = i > 0 && end < n;
        boolean afterPeriod = i > 0 && ".!?".indexOf(text.charAt(i - 1)) >= 0 && end - i == 2;
        if (end - i >= 2 && inside && !(allowAfterPeriod && afterPeriod) && Spans.verbatim(source, piece, i, end)) {
          int from = piece.sourceStart(i);
          int to = piece.sourceEnd(end);
          context.report("Use a single space instead of " + (end - i) + " spaces.", from, to,
              Fix.of("Collapse the spaces.", TextEdit.replace(from, to, " ")));
        }
        i = end;
      }
    }
  }
}
