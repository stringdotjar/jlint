/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.performance;

import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleProvider;
import java.util.List;

/**
 * Provides the built-in performance rules: allocations in hot code, iterators in hot code and reflection.
 *
 * <p>It is registered through {@code META-INF/services}, so a {@code RuleRegistry} finds it automatically.
 */
public final class PerformanceRuleProvider implements RuleProvider {

  /** The id of this provider. */
  public static final String ID = "jlint-performance";

  /** Creates the provider, as the service loader requires. */
  public PerformanceRuleProvider() {}

  @Override
  public String id() {
    return ID;
  }

  @Override
  public List<Rule> rules() {
    return List.of(new HotPathAllocationRule(), new IteratorInHotPathRule(), new NoReflectionRule());
  }
}
