/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.Set;

/**
 * Requires the suffix of a {@code long} literal to be an uppercase {@code L}.
 *
 * <p>A lowercase {@code l} looks almost exactly like the digit {@code 1} in many fonts, so {@code 1001l} is easy to
 * misread as {@code 10011}. The uppercase {@code L} cannot be confused with a digit.
 *
 * <p>The fix replaces the {@code l} with {@code L}.
 */
public final class UpperEllRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "upper-ell";

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STYLE)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.ERROR)
      .summary("Requires an uppercase L as the suffix of long literals.")
      .description("""
          A lowercase l at the end of a long literal is easily mistaken for the digit 1, so 100l can read as 1001. \
          The rule reports long literals that end in a lowercase l (decimal, hexadecimal, octal and binary) and \
          offers a fix that changes the suffix to L.""")
      .example(CodeExample.good("""
          class Limits {

            static final long MAX = 100L;
            static final long MASK = 0xFFL;
          }
          """))
      .example(CodeExample.bad("""
          class Limits {

            static final long MAX = 100l;
          }
          """, "Write 100L so the suffix cannot be read as a digit."))
      .build();

  /** Creates the rule. */
  public UpperEllRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public FileCheck start(RuleContext ctx) {
    return new FileCheck() {
      @Override
      public Set<Tree.Kind> kinds() {
        return Set.of(Tree.Kind.LONG_LITERAL);
      }

      @Override
      public void enter(TreePath path) {
        Tree literal = path.getLeaf();
        int end = ctx.endOf(literal);
        if (ctx.source().charAt(end - 1) == 'l') {
          ctx.report("Use an uppercase 'L' for the suffix of this long literal.", ctx.startOf(literal), end,
              Fix.of("Change the suffix to an uppercase L.", TextEdit.replace(end - 1, end, "L")));
        }
      }
    };
  }
}
