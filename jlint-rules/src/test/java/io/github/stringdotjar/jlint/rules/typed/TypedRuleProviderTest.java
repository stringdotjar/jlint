/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.Tier;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import io.github.stringdotjar.jlint.config.JlintConfig;
import io.github.stringdotjar.jlint.engine.EngineRuleProvider;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TypedRuleProviderTest {

  private static final List<String> IDS =
      List.of("banned-apis", "deprecated-usage", "link-resolves", "nullability-annotations");

  private static final Map<String, Map<String, Object>> EXAMPLE_OPTIONS =
      Map.of("banned-apis", Map.of("apis", List.of("java.util.List#getFirst")));

  @Test
  void providesEveryRuleOnce() {
    TypedRuleProvider provider = new TypedRuleProvider();
    assertEquals(TypedRuleProvider.ID, provider.id());
    List<String> ids = provider.rules().stream().map(rule -> rule.meta().id()).toList();
    assertEquals(IDS, ids);
    assertEquals(IDS.size(), new HashSet<>(ids).size());
  }

  @Test
  void isDiscoveredThroughTheServiceLoader() {
    RuleRegistry registry = RuleRegistry.load(getClass().getClassLoader());
    for (String id : IDS) {
      assertEquals(TypedRuleProvider.ID, registry.providerOf(id).orElseThrow(), id);
    }
  }

  @Test
  void everyRuleIsTypedAndFullyDocumented() {
    for (Rule rule : new TypedRuleProvider().rules()) {
      RuleMeta meta = rule.meta();
      String id = meta.id();
      assertEquals(Tier.TYPED, meta.tier(), id);
      assertTrue(id.matches("[a-z]+(-[a-z]+)*"), id);
      assertTrue(meta.summary().endsWith("."), id);
      assertTrue(meta.description().contains("typed analysis"), id);
      assertTrue(meta.examples().stream().anyMatch(CodeExample::compliant), id + " needs a good example");
      assertTrue(meta.examples().stream().anyMatch(example -> !example.compliant()), id + " needs a bad example");
      Set<String> names = new HashSet<>();
      meta.options().forEach(option -> {
        assertTrue(option.name().matches("[a-z]+(-[a-z]+)*"), option.name());
        assertFalse(option.description().isBlank(), option.name());
        names.add(option.name());
      });
      assertEquals(meta.options().size(), names.size(), id);
    }
  }

  @Test
  void everyExampleBehavesAsLabeled() {
    for (Rule rule : new TypedRuleProvider().rules()) {
      RuleHarness.verifyExamples(rule, EXAMPLE_OPTIONS.getOrDefault(rule.meta().id(), Map.of()));
    }
  }

  @Test
  void presetsSetTheDocumentedLevels() throws ConfigException {
    RuleRegistry registry = RuleRegistry.of(List.of(new EngineRuleProvider(), new TypedRuleProvider()));
    JlintConfig recommended = config(registry, "recommended");
    JlintConfig strict = config(registry, "strict");
    Path file = Path.of("A.java");
    assertEquals(Level.WARN, recommended.forFile(file).level("deprecated-usage"));
    assertEquals(Level.WARN, recommended.forFile(file).level("link-resolves"));
    assertEquals(Level.OFF, recommended.forFile(file).level("banned-apis"));
    assertEquals(Level.OFF, recommended.forFile(file).level("nullability-annotations"));
    assertEquals(Level.ERROR, strict.forFile(file).level("deprecated-usage"));
    assertEquals(Level.ERROR, strict.forFile(file).level("link-resolves"));
    assertEquals(Level.OFF, strict.forFile(file).level("banned-apis"));
    assertEquals(Level.OFF, strict.forFile(file).level("nullability-annotations"));
  }

  private static JlintConfig config(RuleRegistry registry, String preset)
      throws ConfigException {
    return new ConfigLoader(registry).parse("extends: [\"jlint:" + preset + "\"]\n", Path.of("."), "test.yml");
  }
}
