/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleProvider;
import java.util.List;

/**
 * Provides the built-in code rules: modifier order, redundant modifiers, braces, long literal suffixes, one
 * variable per declaration, naming, banned syntax and banned types.
 *
 * <p>It is registered through {@code META-INF/services}, so a {@code RuleRegistry} finds it automatically.
 */
public final class CodeRuleProvider implements RuleProvider {

  /** The id of this provider. */
  public static final String ID = "jlint-code";

  /** Creates the provider, as the service loader requires. */
  public CodeRuleProvider() {}

  @Override
  public String id() {
    return ID;
  }

  @Override
  public List<Rule> rules() {
    return List.of(new ModifierOrderRule(), new RedundantModifierRule(), new NeedBracesRule(), new UpperEllRule(),
        new OneVarPerDeclarationRule(), new NamingRule(), new BannedSyntaxRule(), new BannedTypesRule());
  }
}
