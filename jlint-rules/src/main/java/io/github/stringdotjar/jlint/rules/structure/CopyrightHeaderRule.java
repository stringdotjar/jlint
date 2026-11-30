/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Glob;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Requires every source file to start with a copyright header that matches a template.
 *
 * <p>The template is the header written out as it should look. Two placeholders make it flexible: {@code {year}}
 * accepts any four digit year or a range such as {@code 2024-2026}, and {@code {any}} accepts any text on the rest of
 * the line, for example a name. Everything else must match exactly, except that line endings may be {@code \n} or
 * {@code \r\n}. Blank lines before the header are ignored.
 *
 * <p>With the default empty template the rule does nothing, so it stays off until a project writes its header. The fix
 * inserts the template with the current year when the file has no header at all. It is not offered when the template
 * contains {@code {any}} (the rule cannot invent that text) or when the file already starts with a comment other than
 * a doc comment, because that is probably an old or different header that a person should look at.
 */
public final class CopyrightHeaderRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "copyright-header";

  private static final Pattern PLACEHOLDER = Pattern.compile("\\{year}|\\{any}");

  private static final String YEAR_PATTERN = "\\d{4}(?:\\s*-\\s*\\d{4})?";

  private static final Map<String, Object> EXAMPLE_OPTIONS =
      Map.of("template", "/*\n * Copyright (c) {year} {any}\n */");

  private static final Map<String, Object> FIXED_EXAMPLE_OPTIONS =
      Map.of("template", "/*\n * Copyright (c) {year} Example Authors\n */");

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STRUCTURE)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.OFF)
      .summary("Requires each source file to start with a matching copyright header.")
      .description("""
          The header is described by a template: {year} matches a four digit year or a range like 2024-2026, and \
          {any} matches any text up to the end of the line. The rule needs a template, so the presets leave it off \
          until a project configures one. When the template has no {any}, the fix inserts it with the current \
          year into files that have no header at all. Files matching skip, such as package-info.java, are \
          ignored.""")
      .option(OptionSpec.string("template", "", """
          The header text, with the placeholders {year} and {any}. An empty template turns the rule into a no-op."""))
      .option(OptionSpec.stringList("skip", List.of("**/package-info.java", "**/module-info.java"), """
          Glob patterns of files that need no header."""))
      .example(CodeExample.good("""
          /*
           * Copyright (c) 2026 Example Authors
           */
          package demo;

          class Header {}
          """).with(EXAMPLE_OPTIONS))
      .example(CodeExample.bad("""
          package demo;

          class Header {}
          """, "The file has no header.").with(EXAMPLE_OPTIONS))
      .example(CodeExample.bad("""
          package demo;

          class Header {}
          """, "The fix inserts the template with the current year.").with(FIXED_EXAMPLE_OPTIONS))
      .build();

  /** Creates the rule. */
  public CopyrightHeaderRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public List<OptionProblem> validate(RuleOptions options) {
    return OptionProblem.invalidGlobs("skip", options.stringList("skip"));
  }

  @Override
  public @Nullable FileCheck start(RuleContext ctx) {
    String template = ctx.options().string("template").strip();
    if (template.isEmpty() || Glob.matchesAny(ctx.options().stringList("skip"), ctx.file())) {
      return null;
    }
    Pattern pattern = compile(template);
    return new FileCheck() {
      @Override
      public void finish() {
        String source = ctx.source();
        int from = source.startsWith("﻿") ? 1 : 0;
        int body = from;
        while (body < source.length() && Character.isWhitespace(source.charAt(body))) {
          body++;
        }
        Matcher matcher = pattern.matcher(source);
        matcher.region(body, source.length());
        if (matcher.lookingAt() || source.isBlank()) {
          return;
        }
        boolean otherComment = source.startsWith("//", body)
            || source.startsWith("/*", body) && !source.startsWith("/**", body);
        Fix fix = null;
        if (!otherComment && !template.contains("{any}")) {
          String text = PLACEHOLDER.matcher(template).replaceAll(Year.now().toString()) + "\n\n";
          fix = new Fix("Insert the copyright header.", List.of(TextEdit.insert(0, text)));
        }
        ctx.report(otherComment ? "The copyright header does not match the template."
            : "The file has no copyright header.", 0, Math.min(1, source.length()), fix);
      }
    };
  }

  private static Pattern compile(String template) {
    StringBuilder regex = new StringBuilder();
    Matcher matcher = PLACEHOLDER.matcher(template);
    int last = 0;
    while (matcher.find()) {
      literal(regex, template.substring(last, matcher.start()));
      regex.append(matcher.group().equals("{year}") ? YEAR_PATTERN : "[^\\n]*");
      last = matcher.end();
    }
    literal(regex, template.substring(last));
    return Pattern.compile(regex.toString());
  }

  private static void literal(StringBuilder regex, String text) {
    String[] lines = text.split("\n", -1);
    for (int i = 0; i < lines.length; i++) {
      if (i > 0) {
        regex.append("\\r?\\n");
      }
      if (!lines[i].isEmpty()) {
        regex.append(Pattern.quote(lines[i]));
      }
    }
  }
}
