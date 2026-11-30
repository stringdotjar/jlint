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
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.SourceComment;
import org.jspecify.annotations.Nullable;

/** Reports divider comments that split a file into sections. */
final class NoSectionComments implements Rule {

  static final RuleMeta META = RuleMeta.builder("no-section-comments")
      .category(Category.STYLE)
      .level(Level.WARN)
      .summary("Divider comments that mark sections of a file are not allowed.")
      .description("""
          Comments such as "// ------", "// ======", "/* ***** */", "// ---- Getters ----" or a line of slashes \
          are noise. A well organized file does not need them, because the order of the members already tells the \
          reader where they are. This rule reports a line comment or block comment when a line of it starts or \
          ends with a run of the same divider character (one of - = * # _ ~ + /) that is at least min-run \
          characters long.""")
      .option(OptionSpec.integer("min-run", 4, "The shortest run of one divider character that counts as a divider."))
      .example(CodeExample.good("""
          class A {
            // Getters.
            int x() {
              return 1;
            }
          }
          """))
      .example(CodeExample.bad("""
          class A {
            // ---- Getters ----
            int x() {
              return 1;
            }
          }
          """))
      .build();

  private static final String DIVIDERS = "-=*#_~+/";

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext context) {
    int min = Math.max(2, context.options().integer("min-run"));
    return new FileCheck() {
      @Override
      public void finish() {
        for (SourceComment comment : context.comments()) {
          if (comment.kind() != CommentKind.MARKDOWN_DOC && divider(comment, min)) {
            context.report("This divider comment marks a section; remove it and let the code order speak.",
                comment.start(), comment.end());
          }
        }
      }
    };
  }

  private static boolean divider(SourceComment comment, int min) {
    boolean any = false;
    for (CommentLines.Line line : CommentLines.of(comment, min)) {
      String text = line.text().strip();
      if (comment.kind() == CommentKind.JAVADOC && text.codePoints().anyMatch(Character::isLetterOrDigit)) {
        return false;
      }
      any |= dividerLine(text, min);
    }
    return any;
  }

  private static boolean dividerLine(String text, int min) {
    if (text.isEmpty()) {
      return false;
    }
    char first = text.charAt(0);
    char last = text.charAt(text.length() - 1);
    return DIVIDERS.indexOf(first) >= 0 && run(text, 0, 1) >= min
        || DIVIDERS.indexOf(last) >= 0 && run(text, text.length() - 1, -1) >= min;
  }

  private static int run(String text, int from, int step) {
    char c = text.charAt(from);
    int n = 0;
    for (int i = from; i >= 0 && i < text.length() && text.charAt(i) == c; i += step) {
      n++;
    }
    return n;
  }
}
