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
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.SourceComment;
import io.github.stringdotjar.jlint.doc.ProseExtractor;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Reports Markdown markup inside plain comments. */
final class CommentMarkup implements Rule {

  static final RuleMeta META = RuleMeta.builder("comment-markup")
      .category(Category.DOCS)
      .level(Level.INFO)
      .summary("Plain comments must not contain Markdown markup.")
      .description("""
          Only documentation comments are rendered. In a plain comment (// or a block comment) markup such as \
          **bold**, `code`, __emphasis__ or a # heading is never rendered and just adds visual noise. This rule \
          reports it. Lines that look like commented-out code and tool directives are skipped.""")
      .example(CodeExample.good("""
          class A {
            // Keeps the cache warm.
            int x;
          }
          """))
      .example(CodeExample.bad("""
          class A {
            // Keeps the **cache** warm.
            int x;
          }
          """))
      .build();

  private static final List<String> DIRECTIVES =
      List.of("jlint:", "noinspection", "@formatter:", "CHECKSTYLE:", "NOPMD", "NOSONAR", "spotless:");

  private static final Pattern BOLD = Pattern.compile("\\*\\*(?=\\S)[^*\\n]+?(?<=\\S)\\*\\*");
  private static final Pattern UNDERSCORE = Pattern.compile("(?<!\\w)__(?=\\S)[^_\\n]+?(?<=\\S)__(?!\\w)");
  private static final Pattern CODE = Pattern.compile("`[^`\\n]+`");
  private static final Pattern HEADING = Pattern.compile("^\\s*(#{1,6})\\s+\\S");

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext context) {
    return new FileCheck() {
      @Override
      public void finish() {
        for (SourceComment comment : context.comments()) {
          if (comment.kind() == CommentKind.LINE || comment.kind() == CommentKind.BLOCK) {
            for (CommentLines.Line line : CommentLines.of(comment, 4)) {
              check(context, line);
            }
          }
        }
      }
    };
  }

  private static void check(RuleContext context, CommentLines.Line line) {
    String text = line.text();
    String stripped = text.strip();
    if (stripped.isEmpty() || ProseExtractor.looksLikeCode(stripped)) {
      return;
    }
    for (String directive : DIRECTIVES) {
      if (stripped.startsWith(directive)) {
        return;
      }
    }
    find(context, line, BOLD, "bold markup (**text**)");
    find(context, line, UNDERSCORE, "bold markup (__text__)");
    find(context, line, CODE, "a code span (backticks)");
    Matcher heading = HEADING.matcher(text);
    if (heading.find()) {
      context.report("A Markdown heading is not rendered in a plain comment; write a plain sentence.",
          line.start() + heading.start(1), line.start() + heading.end(1));
    }
  }

  private static void find(RuleContext context, CommentLines.Line line, Pattern pattern, String what) {
    Matcher m = pattern.matcher(line.text());
    while (m.find()) {
      context.report("Plain comments are not rendered; remove " + what + ".", line.start() + m.start(),
          line.start() + m.end());
    }
  }
}
