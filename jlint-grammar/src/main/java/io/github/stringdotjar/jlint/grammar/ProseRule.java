/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The common base of the grammar rules, which read the prose of a file and report from inside
 * {@link Rule#start(RuleContext)}.
 *
 * <p>Grammar rules need no syntax tree walk, so they do all of their work in {@code start} and return no
 * {@link FileCheck}. A subclass says when it applies at all, for example only for English, and then checks the
 * prose pieces in source order.
 */
abstract class ProseRule implements Rule {

  /**
   * Checks every prose piece of the file, unless the rule does not apply.
   *
   * @param context the file context
   * @return always {@code null}, because the work is already done
   */
  @Override
  public final @Nullable FileCheck start(RuleContext context) {
    if (applies(context)) {
      check(context, context.prose());
    }
    return null;
  }

  /**
   * Tells whether the rule makes sense for the language of the file.
   *
   * @param context the file context
   * @return {@code true} if the rule should run; the default is always
   */
  boolean applies(RuleContext context) {
    return true;
  }

  /**
   * Checks the prose of one file.
   *
   * @param context the file context, used to report findings
   * @param prose every prose piece of the file, in source order
   */
  abstract void check(RuleContext context, List<Prose> prose);
}
