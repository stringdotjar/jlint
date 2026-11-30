/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.List;
import java.util.Map;

/** A rule set that flags and fixes the word TODO and flags the word FIXME at a configurable level. */
public final class TestRules implements RuleProvider {

  /** Creates the provider; the service loader calls this. */
  public TestRules() {}

  @Override
  public String id() {
    return "cli-test";
  }

  @Override
  public List<Rule> rules() {
    RuleMeta todo = RuleMeta.builder("fixture/no-todo").category(Category.STYLE).tier(Tier.SYNTAX)
        .level(Level.ERROR).summary("Finds TODO markers.")
        .description("Reports every TODO and offers to replace it.")
        .option(OptionSpec.choice("word", "DONE", "The replacement word.", "DONE", "FINISHED"))
        .option(OptionSpec.stringList("skip", List.of(), "Names to skip."))
        .example(CodeExample.bad("int a; // TODO", "A marker is left."))
        .example(CodeExample.good("int a;"))
        .example(CodeExample.good("int b;").with(Map.of("word", "DONE"))).build();
    RuleMeta fixme = RuleMeta.builder("fixture/no-fixme").category(Category.CORRECTNESS).tier(Tier.SYNTAX)
        .level(Level.WARN).summary("Finds FIXME markers.").build();
    return List.of(rule(todo, "TODO", true), rule(fixme, "FIXME", false));
  }

  private static Rule rule(RuleMeta meta, String word, boolean fix) {
    return new Rule() {
      @Override
      public RuleMeta meta() {
        return meta;
      }

      @Override
      public FileCheck start(RuleContext ctx) {
        return new FileCheck() {
          @Override
          public void finish() {
            String source = ctx.source();
            for (int i = source.indexOf(word); i >= 0; i = source.indexOf(word, i + 1)) {
              int end = i + word.length();
              if (fix) {
                ctx.report("Found " + word + ".", i, end, Fix.of("Replace it.", TextEdit.replace(i, end, "DONE")));
              } else {
                ctx.report("Found " + word + ".", i, end);
              }
            }
          }
        };
      }
    };
  }
}
