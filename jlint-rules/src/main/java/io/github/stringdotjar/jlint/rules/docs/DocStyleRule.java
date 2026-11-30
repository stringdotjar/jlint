/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.CommentKind;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.SourceComment;
import io.github.stringdotjar.jlint.doc.DocStyleConverter;
import org.jspecify.annotations.Nullable;

/** Reports documentation comments written in the wrong style and converts them when it is safe. */
final class DocStyleRule implements Rule {

  static final RuleMeta META = RuleMeta.builder("doc-style")
      .category(Category.DOCS)
      .fixable()
      .level(Level.WARN)
      .summary("Documentation comments must use the configured style.")
      .description("""
          Java accepts classic comments (starting with /**) and, since Java 23, Markdown comments made of /// \
          lines. Mixing the two makes a code base harder to read. This rule reports every documentation comment \
          that is written in the other style than the one wanted.

          By default the wanted style comes from docs.style in the configuration (inherit). When that is either, \
          nothing is reported, so the rule only acts for projects that picked a style. Markdown is never required \
          when java is below 23. Where the comment can be converted without changing its meaning, the finding \
          comes with a fix; otherwise the message explains why it cannot be converted.""")
      .option(OptionSpec.choice("style", "inherit", "The wanted style; inherit uses docs.style from the configuration.",
          "inherit", "markdown", "classic", "either"))
      .example(CodeExample.good("""
          /** A classic comment. */
          class A {}
          """))
      .example(CodeExample.bad("""
          /// A Markdown comment.
          class A {}
          """, "Reported when the wanted style is classic."))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext context) {
    String chosen = context.options().choice("style");
    String wanted = chosen.equals("inherit") ? context.settings().docStyle().id() : chosen;
    if (wanted.equals("either") || wanted.equals("markdown") && context.settings().javaRelease() < 23) {
      return null;
    }
    boolean markdown = wanted.equals("markdown");
    return new FileCheck() {
      @Override
      public void finish() {
        for (SourceComment comment : context.comments()) {
          if (comment.kind() == (markdown ? CommentKind.JAVADOC : CommentKind.MARKDOWN_DOC)) {
            report(context, comment, markdown);
          }
        }
      }
    };
  }

  private static void report(RuleContext context, SourceComment comment, boolean markdown) {
    DocStyleConverter.Result result = markdown ? DocStyleConverter.toMarkdown(comment, context.source())
        : DocStyleConverter.toClassic(comment, context.source());
    int eol = comment.text().indexOf('\n');
    int end = eol < 0 ? comment.end() : comment.start() + eol;
    if (eol > 0 && comment.text().charAt(eol - 1) == '\r') {
      end--;
    }
    String message = markdown ? "Documentation comments must use the Markdown style (///)."
        : "Documentation comments must use the classic style (/** */).";
    if (result.ok()) {
      context.report(message, comment.start(), end,
          Fix.of(markdown ? "Convert to a Markdown comment." : "Convert to a classic comment.", result.edit(comment)));
    } else {
      context.report(message + " It cannot be converted automatically: " + result.reason(), comment.start(), end);
    }
  }
}
