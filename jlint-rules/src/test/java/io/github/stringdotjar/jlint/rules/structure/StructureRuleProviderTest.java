/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Glob;
import io.github.stringdotjar.jlint.api.RuleProvider;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;

class StructureRuleProviderTest {

  @Test
  void providesAllRulesWithCompleteMetadata() {
    StructureRuleProvider provider = new StructureRuleProvider();
    assertEquals("jlint-structure", provider.id());
    List<String> ids = provider.rules().stream().map(r -> r.meta().id()).toList();
    assertEquals(List.of("field-layout", "member-order", "overload-order", "no-star-imports", "no-inline-fqn",
        "copyright-header"), ids);
    provider.rules().forEach(rule -> {
      assertEquals("structure", rule.meta().category().id());
      assertTrue(rule.meta().summary().endsWith("."), rule.meta().id());
      assertTrue(rule.meta().examples().stream().anyMatch(e -> e.compliant()), rule.meta().id());
      assertTrue(rule.meta().examples().stream().anyMatch(e -> !e.compliant()), rule.meta().id());
      assertTrue(rule.meta().description().length() > 100, rule.meta().id());
    });
  }

  @Test
  void isFoundByTheServiceLoader() {
    boolean found = ServiceLoader.load(RuleProvider.class).stream()
        .anyMatch(p -> p.type() == StructureRuleProvider.class);
    assertTrue(found);
  }

  @Test
  void fileGlobMatchesPathsAndTrailingParts() {
    assertTrue(Glob.matchesAny(List.of("**/package-info.java"), Path.of("/p/src/a/package-info.java")));
    assertTrue(Glob.matchesAny(List.of("src/test/**"), Path.of("/p/src/test/java/A.java")));
    assertTrue(Glob.matchesAny(List.of("*.java"), Path.of("A.java")));
    assertTrue(Glob.matchesAny(List.of("A?.java"), Path.of("Ab.java")));
    assertFalse(Glob.matchesAny(List.of("*.java"), Path.of("a/b/A.kt")));
    assertFalse(Glob.matchesAny(List.of("A?.java"), Path.of("A/.java")));
    assertFalse(Glob.matchesAny(List.of(), Path.of("A.java")));
    assertTrue(Glob.compile("a/**").matches("a/b/c"));
  }
}
