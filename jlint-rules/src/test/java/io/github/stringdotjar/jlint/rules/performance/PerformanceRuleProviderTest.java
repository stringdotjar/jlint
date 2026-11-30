/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.performance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.RuleProvider;
import java.util.List;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;

class PerformanceRuleProviderTest {

  @Test
  void providesAllRulesWithCompleteMetadata() {
    PerformanceRuleProvider provider = new PerformanceRuleProvider();
    assertEquals("jlint-performance", provider.id());
    List<String> ids = provider.rules().stream().map(r -> r.meta().id()).toList();
    assertEquals(List.of("hot-path-allocation", "iterator-in-hot-path", "no-reflection"), ids);
    provider.rules().forEach(rule -> {
      assertEquals("performance", rule.meta().category().id());
      assertTrue(rule.meta().summary().endsWith("."), rule.meta().id());
      assertTrue(rule.meta().examples().stream().anyMatch(e -> e.compliant()), rule.meta().id());
      assertTrue(rule.meta().examples().stream().anyMatch(e -> !e.compliant()), rule.meta().id());
      assertTrue(rule.meta().description().length() > 100, rule.meta().id());
    });
  }

  @Test
  void isFoundByTheServiceLoader() {
    boolean found = ServiceLoader.load(RuleProvider.class).stream()
        .anyMatch(p -> p.type() == PerformanceRuleProvider.class);
    assertTrue(found);
  }
}
