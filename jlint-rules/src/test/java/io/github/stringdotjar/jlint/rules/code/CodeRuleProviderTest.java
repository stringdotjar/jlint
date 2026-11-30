/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.ServiceLoader;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CodeRuleProviderTest {

  @Test
  void providesAllRulesWithCompleteMetadata() {
    CodeRuleProvider provider = new CodeRuleProvider();
    assertEquals("jlint-code", provider.id());
    List<String> ids = provider.rules().stream().map(r -> r.meta().id()).toList();
    assertEquals(List.of("modifier-order", "redundant-modifier", "need-braces", "upper-ell",
        "one-var-per-declaration", "naming", "banned-syntax", "banned-types"), ids);
    provider.rules().forEach(rule -> {
      assertTrue(rule.meta().summary().endsWith("."), rule.meta().id());
      assertTrue(rule.meta().examples().stream().anyMatch(e -> e.compliant()), rule.meta().id());
      assertTrue(rule.meta().examples().stream().anyMatch(e -> !e.compliant()), rule.meta().id());
    });
  }

  @Test
  void isFoundByTheServiceLoader() {
    boolean found = ServiceLoader.load(RuleProvider.class).stream()
        .anyMatch(p -> p.type() == CodeRuleProvider.class);
    assertTrue(found);
  }
}
