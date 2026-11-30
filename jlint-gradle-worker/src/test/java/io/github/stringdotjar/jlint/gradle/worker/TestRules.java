/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle.worker;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.List;

/** A rule set that flags and fixes the word TODO. */
public final class TestRules implements RuleProvider {

  /** Creates the provider; the service loader calls this. */
  public TestRules() {}

  @Override
  public String id() {
    return "worker-test";
  }

  @Override
  public List<Rule> rules() {
    RuleMeta meta = RuleMeta.builder("fixture/no-todo").category(Category.STYLE).tier(Tier.SYNTAX)
        .level(Level.ERROR).summary("Finds TODO markers.").build();
    return List.of(new Rule() {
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
            for (int i = source.indexOf("TODO"); i >= 0; i = source.indexOf("TODO", i + 1)) {
              ctx.report("Found TODO.", i, i + 4, Fix.of("Replace TODO.", TextEdit.replace(i, i + 4, "DONE")));
            }
          }
        };
      }
    });
  }
}
