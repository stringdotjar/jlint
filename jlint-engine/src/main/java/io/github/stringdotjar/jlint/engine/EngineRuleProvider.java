/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleProvider;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Registers the engine's own rule ids so they appear in registries, configuration and documentation.
 *
 * <p>The rules it returns never check anything themselves; the {@link Linter} produces their findings directly.
 * The provider is registered for {@code ServiceLoader}, so {@code RuleRegistry.load(...)} includes it.
 */
public final class EngineRuleProvider implements RuleProvider {

  /** Creates the provider. */
  public EngineRuleProvider() {}

  @Override
  public String id() {
    return "jlint";
  }

  @Override
  public List<Rule> rules() {
    List<Rule> rules = new ArrayList<>();
    for (RuleMeta meta : EngineRules.METAS) {
      rules.add(new Rule() {
        @Override
        public RuleMeta meta() {
          return meta;
        }

        @Override
        public @Nullable FileCheck start(RuleContext context) {
          return null;
        }
      });
    }
    return rules;
  }
}
