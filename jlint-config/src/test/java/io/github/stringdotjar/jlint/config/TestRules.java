/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

final class TestRules {

  static final RuleMeta LINE_LENGTH = RuleMeta.builder("line-length")
      .category(Category.STYLE)
      .summary("Lines must be short.")
      .option(OptionSpec.integer("max", 120, "The limit."))
      .option(OptionSpec.stringList("ignore-patterns", List.of(), "Patterns to skip."))
      .build();

  static final RuleMeta NO_TABS = RuleMeta.builder("no-tabs")
      .category(Category.STYLE)
      .summary("Tabs are not allowed.")
      .level(Level.ERROR)
      .build();

  static final RuleMeta NAMING = RuleMeta.builder("naming")
      .category(Category.STYLE)
      .summary("Names follow conventions.")
      .level(Level.OFF)
      .option(OptionSpec.choice("style", "camel", "The casing.", "camel", "snake"))
      .option(OptionSpec.stringMap("aliases", Map.of(), "Accepted aliases."))
      .option(OptionSpec.bool("strict", false, "Whether to be strict."))
      .option(OptionSpec.string("prefix", "", "A required prefix."))
      .build();

  static final RuleRegistry REGISTRY = RuleRegistry.of(List.of(new RuleProvider() {
    @Override
    public String id() {
      return "test";
    }

    @Override
    public List<Rule> rules() {
      return List.of(rule(LINE_LENGTH), rule(NO_TABS), rule(NAMING));
    }
  }));

  private TestRules() {}

  private static Rule rule(RuleMeta meta) {
    return new Rule() {
      @Override
      public RuleMeta meta() {
        return meta;
      }

      @Override
      public @Nullable FileCheck start(RuleContext context) {
        return null;
      }
    };
  }
}
