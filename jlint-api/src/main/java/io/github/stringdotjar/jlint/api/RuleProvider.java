/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.List;
import java.util.ServiceLoader;

/**
 * A service that contributes a set of rules.
 *
 * <p>Every rule set, built in or third party, is discovered the same way: through {@link ServiceLoader}. To publish a
 * rule set, implement this interface with a public no-argument constructor and list the implementation's binary name
 * in a resource named {@code META-INF/services/io.github.stringdotjar.jlint.api.RuleProvider}. Tools then find it
 * with {@link RuleRegistry#load(ClassLoader)}.
 *
 * <p>A rule set may also contribute preset fragments by shipping resources named
 * {@code jlint/presets/<name>.yml}; see the configuration module for how they are merged.
 */
public interface RuleProvider {

  /**
   * Returns a short identifier of this rule set, used in diagnostics.
   *
   * @return a kebab-case identifier, such as {@code "builtin"} or {@code "grammar"}
   */
  String id();

  /**
   * Returns the rules of this set.
   *
   * <p>The registry calls this once, so creating the rules here is fine.
   *
   * @return the rules; every rule identifier must be unique across all providers
   */
  List<Rule> rules();
}
