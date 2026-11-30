/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleProvider;
import java.util.List;

/**
 * Provides the built-in structure rules: field layout, member order, overload order, star imports, inline qualified
 * names and the copyright header.
 *
 * <p>It is registered through {@code META-INF/services}, so a {@code RuleRegistry} finds it automatically.
 */
public final class StructureRuleProvider implements RuleProvider {

  /** The id of this provider. */
  public static final String ID = "jlint-structure";

  /** Creates the provider, as the service loader requires. */
  public StructureRuleProvider() {}

  @Override
  public String id() {
    return ID;
  }

  @Override
  public List<Rule> rules() {
    return List.of(new FieldLayoutRule(), new MemberOrderRule(), new OverloadOrderRule(), new NoStarImportsRule(),
        new NoInlineFqnRule(), new CopyrightHeaderRule());
  }
}
