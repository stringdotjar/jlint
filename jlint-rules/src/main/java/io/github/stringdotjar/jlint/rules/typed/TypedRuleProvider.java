/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleProvider;
import java.util.List;
import java.util.ServiceLoader;

/**
 * Registers the typed rules of this package with the engine.
 *
 * <p>The provider is discovered through {@link ServiceLoader}. The rules are {@code banned-apis},
 * {@code deprecated-usage}, {@code link-resolves} and {@code nullability-annotations}. All of them need typed
 * analysis and are skipped, with a note, when it is off.
 */
public final class TypedRuleProvider implements RuleProvider {

  /** The id of this provider. */
  public static final String ID = "jlint-typed";

  /** Creates the provider, as the service loader requires. */
  public TypedRuleProvider() {}

  @Override
  public String id() {
    return ID;
  }

  @Override
  public List<Rule> rules() {
    return List.of(new BannedApisRule(), new DeprecatedUsageRule(), new LinkResolvesRule(),
        new NullabilityAnnotationsRule());
  }
}
