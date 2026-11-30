/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.languagetool;

import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleProvider;
import java.util.List;
import java.util.ServiceLoader;

/**
 * Registers the LanguageTool rule with the engine.
 *
 * <p>The provider is discovered through {@link ServiceLoader}, so putting this module on the class path
 * makes the rule {@code languagetool} available. The rule stays silent until {@code grammar.languagetool.enabled} is
 * {@code true} in {@code jlint.yml}, so having the jar around costs nothing.
 */
public final class LanguageToolProvider implements RuleProvider {

  @Override
  public String id() {
    return "jlint-languagetool";
  }

  @Override
  public List<Rule> rules() {
    return List.of(new LanguageToolRule());
  }
}
