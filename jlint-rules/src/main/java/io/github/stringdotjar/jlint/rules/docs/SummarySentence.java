/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.doc.DocComment;
import io.github.stringdotjar.jlint.doc.InlineTag;
import io.github.stringdotjar.jlint.doc.Span;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Checks the first sentence of every documentation comment. */
final class SummarySentence implements Rule {

  static final RuleMeta META = RuleMeta.builder("summary-sentence")
      .category(Category.DOCS)
      .level(Level.WARN)
      .summary("Documentation comments must start with a one-sentence summary that ends with a period.")
      .description("""
          Tools such as the Javadoc index use the first sentence of a comment as its summary, so it should stand \
          on its own. This rule reports a comment that has no description, a summary that does not end with a \
          period, a summary that starts with one of the forbidden phrases (such as "This method"), and, when \
          single-sentence is on, a first paragraph that holds more than one sentence. Put the details in a new \
          paragraph after the summary.

          Comments that consist of an inheritDoc or inline return tag are skipped.""")
      .option(OptionSpec.stringList("forbidden-starts", List.of(),
          "Phrases the summary must not start with, such as \"This method\". Case is ignored."))
      .option(OptionSpec.bool("single-sentence", true,
          "Require the first paragraph to contain only the summary sentence."))
      .example(CodeExample.good("""
          /**
           * Adds two numbers.
           *
           * <p>Overflow wraps around silently.
           */
          class Adder {}
          """))
      .example(CodeExample.bad("""
          /** Adds two numbers */
          class Adder {}
          """, "The summary does not end with a period."))
      .example(CodeExample.bad("""
          /** Adds two numbers. Overflow wraps around silently. */
          class Adder {}
          """, "The first paragraph holds two sentences."))
      .build();

  private static final Pattern BLOCK_START = Pattern.compile(
      "<(p|ul|ol|pre|table|h[1-6]|blockquote|dl|hr)\\b|```|~~~", Pattern.CASE_INSENSITIVE);

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext context) {
    List<String> forbidden = context.options().stringList("forbidden-starts");
    boolean single = context.options().bool("single-sentence");
    return new FileCheck() {
      @Override
      public void finish() {
        for (DocComment doc : new Docs(context).all()) {
          check(context, doc, forbidden, single);
        }
      }
    };
  }

  private static void check(RuleContext context, DocComment doc, List<String> forbidden, boolean single) {
    for (InlineTag tag : doc.inlineTags()) {
      if ((tag.name().equals("inheritDoc") || tag.name().equals("return"))
          && tag.span().start() >= doc.description().start() && tag.span().end() <= doc.description().end()) {
        return;
      }
    }
    Span summary = doc.summary();
    if (summary == null) {
      int start = doc.comment().start();
      context.report("The documentation comment has no summary sentence.", start, Math.min(doc.comment().end(), start + 3));
      return;
    }
    String text = doc.slice(summary).strip();
    if (!text.endsWith(".")) {
      context.report("The summary sentence must end with a period.", summary.start(), summary.end());
    }
    for (String phrase : forbidden) {
      int n = phrase.length();
      if (n > 0 && text.regionMatches(true, 0, phrase, 0, n)
          && (text.length() == n || !Character.isLetterOrDigit(text.charAt(n)))) {
        context.report("The summary sentence must not start with '" + phrase.strip().toLowerCase(Locale.ROOT) + "'.",
            summary.start(), Math.min(summary.end(), summary.start() + n));
        break;
      }
    }
    if (single) {
      secondSentence(context, doc, summary);
    }
  }

  private static void secondSentence(RuleContext context, DocComment doc, Span summary) {
    Prose body = null;
    for (Prose prose : doc.prose()) {
      if (prose.kind() == ProseKind.JAVADOC_BODY) {
        body = prose;
      }
    }
    if (body == null || body.text().isEmpty()) {
      return;
    }
    int from = summary.end();
    int to = body.sourceStart(0);
    if (to <= from) {
      return;
    }
    String between = doc.slice(new Span(from, to));
    String[] lines = between.split("\\R", -1);
    for (int i = 1; i < lines.length - 1; i++) {
      String line = lines[i].strip();
      if (line.startsWith("///")) {
        line = line.substring(3);
      } else if (line.startsWith("*")) {
        line = line.substring(1);
      }
      if (line.isBlank()) {
        return;
      }
    }
    if (BLOCK_START.matcher(between).find()) {
      return;
    }
    String text = body.text();
    int end = 0;
    while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
      end++;
    }
    context.report("The first paragraph must only hold the summary sentence; start a new paragraph for details.",
        body.sourceStart(0), body.sourceEnd(end));
  }
}
