/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class RuleRegistryTest {

  @Test
  void loadsProvidersThroughServiceLoader() {
    RuleRegistry registry = RuleRegistry.load(getClass().getClassLoader());
    assertEquals(List.of("does-nothing", "no-string-literals"),
        registry.metas().stream().map(RuleMeta::id).toList());
    assertEquals(2, registry.rules().size());
    assertEquals(1, registry.providers().size());
    assertTrue(registry.rule("does-nothing").isPresent());
    assertFalse(registry.rule("missing").isPresent());
    assertEquals(SampleProvider.LITERALS, registry.meta("no-string-literals").orElseThrow());
    assertFalse(registry.meta("missing").isPresent());
    assertEquals("sample", registry.providerOf("does-nothing").orElseThrow());
    assertFalse(registry.providerOf("missing").isPresent());
  }

  @Test
  void rejectsDuplicateRules() {
    RuleProvider other = provider("other", new SampleProvider.LiteralRule());
    IllegalStateException e = assertThrows(IllegalStateException.class,
        () -> RuleRegistry.of(List.of(new SampleProvider(), other)));
    assertTrue(e.getMessage().contains("no-string-literals"));
  }

  @Test
  void rejectsDuplicateProviderIds() {
    RuleProvider other = provider("sample");
    assertThrows(IllegalStateException.class, () -> RuleRegistry.of(List.of(new SampleProvider(), other)));
  }

  private static RuleProvider provider(String id, Rule... rules) {
    return new RuleProvider() {
      @Override
      public String id() {
        return id;
      }

      @Override
      public List<Rule> rules() {
        return List.of(rules);
      }
    };
  }
}
